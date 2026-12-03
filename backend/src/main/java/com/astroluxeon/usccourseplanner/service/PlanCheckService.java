package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest;
import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckResponse;
import com.astroluxeon.usccourseplanner.dto.plan.PlanIssue;
import com.astroluxeon.usccourseplanner.dto.plan.PlanIssue.Kind;
import com.astroluxeon.usccourseplanner.dto.preferences.NormalizedPreferences;
import com.astroluxeon.usccourseplanner.dto.preferences.TimeRangeDto;
import com.astroluxeon.usccourseplanner.exception.InvalidPreferencesException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Checks one term of a plan for time conflicts, clashes with the student's unavailable times and
 * days off, and unit limits. The plan view calls it after every edit, so the student sees
 * problems before saving.
 *
 * <p>Times overlap when one starts before the other ends; back-to-back classes (10:50 end,
 * 10:50 start) don't conflict. TBA meetings never conflict.
 */
@Service
public class PlanCheckService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US);

    private final PreferencesService preferencesService;
    private final PlanCatalogResolver catalogResolver;
    private final PlanAcademicCheckService academicChecks;
    private final PlanSectionCheckService sectionChecks;
    private final PublishedTermService terms;

    public PlanCheckService(PreferencesService preferencesService, PlanCatalogResolver catalogResolver,
                            PlanAcademicCheckService academicChecks, PlanSectionCheckService sectionChecks, PublishedTermService terms) {
        this.preferencesService = preferencesService;
        this.catalogResolver = catalogResolver;
        this.academicChecks = academicChecks;
        this.sectionChecks = sectionChecks;
        this.terms = terms;
    }

    /**
     * Fills in missing details from the catalog, then checks the plan. Uses the preferences in the
     * request, else the signed-in student's saved ones (userId may be null).
     */
    public PlanCheckResponse check(PlanCheckRequest request, UUID userId) {
        if ((request.term() == null) != (request.year() == null)) throw new IllegalArgumentException("term and year must be supplied together.");
        if (request.term() != null) terms.requireAvailable(request.term(), request.year());
        NormalizedPreferences prefs;
        if (request.preferences() != null) {
            prefs = PreferencesNormalizer.normalize(request.preferences());
        } else if (userId != null) {
            prefs = preferencesService.effectivePreferences(userId);
        } else {
            prefs = NormalizedPreferences.NONE;
        }
        PlanCheckResponse checked = check(catalogResolver.resolve(request.courses()), prefs);
        List<PlanIssue> issues = new ArrayList<>(checked.issues());
        issues.addAll(academicChecks.issues(checked.courses(), userId));
        issues.addAll(sectionChecks.issues(checked.courses(), request.term(), request.year()));
        issues.sort(Comparator.comparing(PlanIssue::severity).thenComparing(PlanIssue::kind));
        return new PlanCheckResponse(issues.stream().noneMatch(i -> i.severity() == PlanIssue.Severity.ERROR),
                checked.totalUnits(), checked.minUnits(), checked.maxUnits(), List.copyOf(issues), checked.courses());
    }

    /** Checks courses whose units and section meetings are already filled in. */
    public static PlanCheckResponse check(List<PlanCheckRequest.Course> courses, NormalizedPreferences prefs) {
        List<Placed> placed = flatten(courses);
        List<PlanIssue> issues = new ArrayList<>();

        duplicates(courses, issues);
        excluded(courses, prefs, issues);
        timeConflicts(placed, issues);
        unavailableTimes(placed, prefs, issues);
        daysOff(placed, prefs, issues);
        preferredHours(placed, prefs, issues);

        double total = courses.stream().mapToDouble(c -> c.units() == null ? 0 : c.units()).sum();
        double min = prefs.minUnits() != null ? prefs.minUnits() : PreferencesNormalizer.DEFAULT_MIN_UNITS;
        double max = prefs.maxUnits() != null ? prefs.maxUnits() : PreferencesNormalizer.DEFAULT_MAX_UNITS;
        if (total < min) {
            issues.add(issue(Kind.BELOW_MIN_UNITS, List.of(), List.of(), List.of(), null, null,
                    "This term has " + units(total) + " units, below your minimum of " + units(min) + "."));
        } else if (total > max) {
            issues.add(issue(Kind.ABOVE_MAX_UNITS, List.of(), List.of(), List.of(), null, null,
                    "This term has " + units(total) + " units, above your maximum of " + units(max) + "."));
        }

        issues.sort(Comparator.comparing((PlanIssue i) -> i.severity()).thenComparing(PlanIssue::kind));
        boolean valid = issues.stream().noneMatch(i -> i.severity() == PlanIssue.Severity.ERROR);
        return new PlanCheckResponse(valid, total, min, max, List.copyOf(issues), List.copyOf(courses));
    }

    /** One timed meeting of one section, with the course it belongs to. */
    private record Placed(String courseId, String sectionId, Set<DayOfWeek> days, LocalTime start, LocalTime end) {

        String label() {
            return courseId + " (" + sectionId + ")";
        }
    }

    private static List<Placed> flatten(List<PlanCheckRequest.Course> courses) {
        List<Placed> placed = new ArrayList<>();
        for (PlanCheckRequest.Course course : courses) {
            String courseId = PreferencesNormalizer.courseKey(course.courseId());
            for (PlanCheckRequest.Section section : course.sections()) {
                if (section.meetings() == null) {
                    continue; // not resolved from the catalog; nothing to place
                }
                for (PlanCheckRequest.Meeting meeting : section.meetings()) {
                    if (meeting.start() != null && meeting.end() != null && !meeting.start().isBefore(meeting.end())) {
                        throw new InvalidPreferencesException("Section " + section.sectionId() + " of " + courseId
                                + " has a meeting that ends before it starts.");
                    }
                    if (!meeting.isTba()) {
                        placed.add(new Placed(courseId, section.sectionId(), new TreeSet<>(meeting.days()),
                                meeting.start(), meeting.end()));
                    }
                }
            }
        }
        return placed;
    }

    private static void duplicates(List<PlanCheckRequest.Course> courses, List<PlanIssue> issues) {
        Set<String> seen = new HashSet<>();
        Set<String> reported = new HashSet<>();
        for (PlanCheckRequest.Course course : courses) {
            String id = PreferencesNormalizer.courseKey(course.courseId());
            if (!seen.add(id) && reported.add(id)) {
                issues.add(issue(Kind.DUPLICATE_COURSE, List.of(id), List.of(), List.of(), null, null,
                        id + " is in this term more than once."));
            }
        }
    }

    private static void excluded(List<PlanCheckRequest.Course> courses, NormalizedPreferences prefs,
                                 List<PlanIssue> issues) {
        Set<String> excluded = Set.copyOf(prefs.excludedCourses());
        courses.stream()
                .map(c -> PreferencesNormalizer.courseKey(c.courseId()))
                .distinct()
                .filter(excluded::contains)
                .forEach(id -> issues.add(issue(Kind.EXCLUDED_COURSE, List.of(id), List.of(), List.of(), null, null,
                        id + " is on your list of courses you don't want.")));
    }

    /** Every pair of meetings from different sections that share a day and overlap in time. */
    private static void timeConflicts(List<Placed> placed, List<PlanIssue> issues) {
        for (int i = 0; i < placed.size(); i++) {
            for (int j = i + 1; j < placed.size(); j++) {
                Placed a = placed.get(i);
                Placed b = placed.get(j);
                if (a.sectionId().equals(b.sectionId()) && a.courseId().equals(b.courseId())) {
                    continue;
                }
                List<DayOfWeek> shared = shared(a.days(), b.days());
                if (shared.isEmpty() || !overlaps(a.start(), a.end(), b.start(), b.end())) {
                    continue;
                }
                LocalTime start = later(a.start(), b.start());
                LocalTime end = earlier(a.end(), b.end());
                issues.add(issue(Kind.TIME_CONFLICT,
                        distinct(a.courseId(), b.courseId()), List.of(a.sectionId(), b.sectionId()),
                        shared, start, end,
                        a.label() + " and " + b.label() + " overlap on " + days(shared) + " " + range(start, end) + "."));
            }
        }
    }

    private static void unavailableTimes(List<Placed> placed, NormalizedPreferences prefs, List<PlanIssue> issues) {
        for (Placed p : placed) {
            // Group by block time so a MW class hitting MW blocks gives one issue, not two.
            Map<String, List<DayOfWeek>> hitsByBlock = new LinkedHashMap<>();
            Map<String, TimeRangeDto> blocks = new LinkedHashMap<>();
            for (TimeRangeDto block : prefs.unavailableTimes()) {
                if (p.days().contains(block.day()) && overlaps(p.start(), p.end(), block.start(), block.end())) {
                    String key = block.start() + "-" + block.end();
                    blocks.putIfAbsent(key, block);
                    hitsByBlock.computeIfAbsent(key, k -> new ArrayList<>()).add(block.day());
                }
            }
            hitsByBlock.forEach((key, hitDays) -> {
                TimeRangeDto block = blocks.get(key);
                LocalTime start = later(p.start(), block.start());
                LocalTime end = earlier(p.end(), block.end());
                List<DayOfWeek> sorted = hitDays.stream().sorted().distinct().toList();
                issues.add(issue(Kind.UNAVAILABLE_TIME, List.of(p.courseId()), List.of(p.sectionId()),
                        sorted, start, end,
                        p.label() + " meets during your unavailable time on " + days(sorted) + " "
                                + range(block.start(), block.end()) + "."));
            });
        }
    }

    private static void daysOff(List<Placed> placed, NormalizedPreferences prefs, List<PlanIssue> issues) {
        if (prefs.daysOff().isEmpty()) {
            return;
        }
        Map<String, Set<DayOfWeek>> bySection = new LinkedHashMap<>();
        Map<String, Placed> sections = new LinkedHashMap<>();
        for (Placed p : placed) {
            String key = p.courseId() + "|" + p.sectionId();
            sections.putIfAbsent(key, p);
            for (DayOfWeek day : p.days()) {
                if (prefs.daysOff().contains(day)) {
                    bySection.computeIfAbsent(key, k -> new TreeSet<>()).add(day);
                }
            }
        }
        bySection.forEach((key, blocked) -> {
            Placed p = sections.get(key);
            List<DayOfWeek> sorted = List.copyOf(blocked);
            issues.add(issue(Kind.DAY_OFF, List.of(p.courseId()), List.of(p.sectionId()), sorted, null, null,
                    p.label() + " meets on " + days(sorted) + ", which you wanted to keep free."));
        });
    }

    private static void preferredHours(List<Placed> placed, NormalizedPreferences prefs, List<PlanIssue> issues) {
        LocalTime earliest = prefs.preferredStartTime();
        LocalTime latest = prefs.preferredEndTime();
        if (earliest == null && latest == null) {
            return;
        }
        Set<String> reported = new HashSet<>();
        for (Placed p : placed) {
            boolean early = earliest != null && p.start().isBefore(earliest);
            boolean late = latest != null && p.end().isAfter(latest);
            if ((early || late) && reported.add(p.courseId() + "|" + p.sectionId())) {
                List<DayOfWeek> sorted = List.copyOf(p.days());
                issues.add(issue(Kind.OUTSIDE_PREFERRED_HOURS, List.of(p.courseId()), List.of(p.sectionId()),
                        sorted, p.start(), p.end(),
                        p.label() + " meets " + range(p.start(), p.end()) + ", outside your preferred hours"
                                + preferredWindow(earliest, latest) + "."));
            }
        }
    }

    static boolean overlaps(LocalTime aStart, LocalTime aEnd, LocalTime bStart, LocalTime bEnd) {
        return aStart.isBefore(bEnd) && bStart.isBefore(aEnd);
    }

    private static PlanIssue issue(Kind kind, List<String> courseIds, List<String> sectionIds,
                                   List<DayOfWeek> days, LocalTime start, LocalTime end, String message) {
        return new PlanIssue(kind.severity(), kind, courseIds, sectionIds, days, start, end, message);
    }

    private static List<DayOfWeek> shared(Set<DayOfWeek> a, Set<DayOfWeek> b) {
        return a.stream().filter(b::contains).sorted().toList();
    }

    private static List<String> distinct(String a, String b) {
        return a.equals(b) ? List.of(a) : List.of(a, b);
    }

    private static LocalTime later(LocalTime a, LocalTime b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalTime earlier(LocalTime a, LocalTime b) {
        return a.isBefore(b) ? a : b;
    }

    private static String days(List<DayOfWeek> days) {
        return days.stream()
                .map(d -> PreferencesNormalizer.dayName(d).substring(0, 3))
                .collect(Collectors.joining("/"));
    }

    private static String range(LocalTime start, LocalTime end) {
        return TIME.format(start) + "-" + TIME.format(end);
    }

    private static String preferredWindow(LocalTime earliest, LocalTime latest) {
        if (earliest != null && latest != null) {
            return " (" + range(earliest, latest) + ")";
        }
        return earliest != null ? " (after " + TIME.format(earliest) + ")" : " (before " + TIME.format(latest) + ")";
    }

    private static String units(double units) {
        return units == Math.floor(units) ? String.valueOf((long) units) : String.valueOf(units);
    }
}
