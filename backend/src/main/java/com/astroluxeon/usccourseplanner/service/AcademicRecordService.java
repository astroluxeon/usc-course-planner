package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.model.RecordCourse;
import com.astroluxeon.usccourseplanner.model.Requirement;
import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.parser.StarsParseException;
import com.astroluxeon.usccourseplanner.parser.StarsReport;
import com.astroluxeon.usccourseplanner.repository.AcademicRecordRepository;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.TagRepository;
import com.astroluxeon.usccourseplanner.repository.UserRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** Persists the full parsed report and the effective progress used by the planner atomically. */
@Service
public class AcademicRecordService {
    private static final Pattern CODE = Pattern.compile("^([A-Z]{2,5}) (\\d{3})[A-Za-z]*$");
    private static final Pattern COUNT = Pattern.compile("^(\\d+) COURSES?$");
    private static final Pattern UNITS = Pattern.compile("^(\\d+(?:\\.\\d+)?) UNITS?$");
    private static final Pattern CATEGORY = Pattern.compile("^(?:CATEGORY\\s+)?(GE-[A-H])$");
    private static final Pattern RANGE = Pattern.compile(
            "^([A-Z]{2,5})\\s*(\\d{3})\\s+TO\\s+(?:([A-Z]{2,5})\\s*)?(\\d{3})$");
    private static final Set<String> NON_CREDIT_GRADES = Set.of("F", "W", "WF", "UW", "NP", "NC", "U", "AU");

    private final AcademicRecordRepository records;
    private final UserRepository users;
    private final CourseRepository courses;
    private final TagRepository tags;
    private final ObjectMapper json;

    public AcademicRecordService(AcademicRecordRepository records, UserRepository users,
                                 CourseRepository courses, TagRepository tags, ObjectMapper json) {
        this.records = records;
        this.users = users;
        this.courses = courses;
        this.tags = tags;
        this.json = json;
    }

    @Transactional
    public StarsReport replace(UUID userId, StarsReport report) {
        // Lock the account, rather than a possibly nonexistent record, to serialize first uploads too.
        users.findForAcademicRecordUpdate(userId).orElseThrow(
                () -> new AuthenticationCredentialsNotFoundException("Please log in again."));
        List<String> warnings = new ArrayList<>(report.warnings());
        Map<String, String> canonical = new HashMap<>();
        List<RecordCourse> effectiveCourses = effectiveCourses(report.courses(), canonical, warnings);
        List<Requirement> requirements = requirements(report.requirements(), canonical, warnings);
        AcademicRecord record = records.findByUserId(userId).orElseGet(() -> records.saveAndFlush(new AcademicRecord(userId)));
        record.setMajor(fit(report.student().major(), 128, "Major", warnings));
        record.setMinor(fit(report.student().minor(), 128, "Minor", warnings));
        record.setCourses(effectiveCourses);
        record.setRequired(requirements);
        StarsReport saved = new StarsReport(report.student(), report.units(), report.courses(), report.requirements(),
                List.copyOf(new LinkedHashSet<>(warnings)));
        record.setStarsReport(json.writeValueAsString(saved));
        records.saveAndFlush(record);
        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<StarsReport> findReport(UUID userId) {
        return records.findByUserId(userId).map(AcademicRecord::getStarsReport)
                .map(value -> json.readValue(value, StarsReport.class));
    }

    private List<RecordCourse> effectiveCourses(List<StarsReport.Course> attempts, Map<String, String> canonical,
                                               List<String> warnings) {
        Map<String, StarsReport.Course> effective = new LinkedHashMap<>();
        int excluded = 0;
        Comparator<StarsReport.Course> priority = Comparator.comparingInt(AcademicRecordService::creditPriority)
                .thenComparing(StarsReport.Course::termCode);
        for (StarsReport.Course attempt : attempts) {
            // COMPLETED in the display parser means a finished attempt, including a failing grade.
            // The planner's COMPLETED means credit, so never let failures/withdrawals satisfy prerequisites.
            if (NON_CREDIT_GRADES.contains(attempt.grade()) || ">D".equals(attempt.flag())) {
                excluded++;
                continue;
            }
            String code = canonicalCourse(attempt, canonical);
            if (code.length() > 20) {
                throw new StarsParseException("A course identifier is too long to save. Your previous academic record was kept.");
            }
            effective.merge(code, attempt, (old, next) -> priority.compare(next, old) > 0 ? next : old);
        }
        if (excluded > 0) {
            warnings.add(excluded + " non-credit attempt(s) were retained in the report but excluded from planner credit.");
        }
        List<RecordCourse> out = new ArrayList<>();
        effective.forEach((code, attempt) -> {
            RecordCourse course = new RecordCourse(code, attempt.status());
            course.setTitle(fit(attempt.title(), 200, "Course title", warnings));
            course.setUnits(BigDecimal.valueOf(attempt.units()));
            course.setTaken(attempt.term(), attempt.year());
            out.add(course);
        });
        return out;
    }

    private static int creditPriority(StarsReport.Course course) {
        return switch (course.status()) {
            case COMPLETED -> 3;
            case TRANSFERRED -> 2;
            case INPROGRESS -> 1;
        };
    }

    private List<Requirement> requirements(List<StarsReport.Requirement> blocks, Map<String, String> canonical,
                                           List<String> warnings) {
        List<Requirement> out = new ArrayList<>();
        for (StarsReport.Requirement block : blocks) {
            if ("OK".equals(block.status())) continue;
            for (StarsReport.SubRequirement sub : block.subRequirements()) {
                if (sub.needs() == null || sub.needs().isBlank()) continue;
                String description = fit(block.title() + ": " + sub.title() + " (needs " + sub.needs() + ")",
                        255, "Requirement description", warnings);
                String needs = sub.needs().trim().toUpperCase(Locale.ROOT);
                Matcher count = COUNT.matcher(needs);
                Matcher units = UNITS.matcher(needs);
                int needed = 1;
                BigDecimal unitsNeeded = null;
                boolean understood = true;
                if (count.matches() && Integer.parseInt(count.group(1)) > 0) {
                    needed = Integer.parseInt(count.group(1));
                } else if (units.matches() && new BigDecimal(units.group(1)).signum() > 0) {
                    unitsNeeded = new BigDecimal(units.group(1));
                } else {
                    understood = false;
                }
                String raw = sub.selectFromRaw() == null ? "" : sub.selectFromRaw().trim().toUpperCase(Locale.ROOT);
                Matcher category = CATEGORY.matcher(raw);
                List<String> options = understood ? options(sub, canonical) : List.of();
                Requirement requirement = new Requirement(type(block.title()), description, needed, options);
                requirement.setUnitsNeeded(unitsNeeded);
                if (understood && category.matches()) {
                    tags.findByName(category.group(1)).ifPresent(requirement::setTag);
                }
                if (!understood || (options.isEmpty() && requirement.getTag() == null)) {
                    // Keep an unresolved obligation, so the generator warns rather than silently dropping it.
                    warnings.add("Planner needs review for \"" + sub.title() + "\": " + sub.needs()
                            + ". Its full wording is saved in your report.");
                }
                out.add(requirement);
            }
        }
        return out;
    }

    private List<String> options(StarsReport.SubRequirement sub, Map<String, String> canonical) {
        String raw = sub.selectFromRaw() == null ? "" : sub.selectFromRaw().trim().toUpperCase(Locale.ROOT);
        if (raw.matches(".*\\bTO\\b.*")) {
            Matcher range = RANGE.matcher(raw);
            if (!range.matches() || (range.group(3) != null && !range.group(1).equals(range.group(3)))) return List.of();
            int low = Integer.parseInt(range.group(2));
            int high = Integer.parseInt(range.group(4));
            return courses.findByCodeStartingWith(range.group(1) + " ").stream()
                    .map(Course::getCode).filter(code -> {
                        Matcher match = CODE.matcher(code);
                        return match.matches() && Integer.parseInt(match.group(2)) >= low
                                && Integer.parseInt(match.group(2)) <= high;
                    }).sorted().toList();
        }
        return sub.selectFrom().stream().map(code -> canonicalCode(code, canonical)).distinct().toList();
    }

    private String canonicalCourse(StarsReport.Course course, Map<String, String> canonical) {
        if (!course.uscCourse()) return course.code();
        for (String candidate : course.lookupCandidates()) {
            Optional<Course> exact = courses.findByCodeIgnoreCase(candidate);
            if (exact.isPresent()) {
                canonical.put(course.code(), exact.get().getCode());
                return exact.get().getCode();
            }
        }
        return canonicalCode(course.code(), canonical);
    }

    private String canonicalCode(String code, Map<String, String> canonical) {
        return canonical.computeIfAbsent(code, value -> {
            Optional<Course> exact = courses.findByCodeIgnoreCase(value);
            if (exact.isPresent()) return exact.get().getCode();
            Matcher match = CODE.matcher(value);
            if (!match.matches()) return value;
            String bare = match.group(1) + " " + match.group(2);
            List<Course> matches = courses.findByCodeStartingWith(bare).stream()
                    .filter(c -> c.getCode().equals(bare) || CatalogCourseTitleResolver.isSameCourseWithSuffix(bare, c.getCode()))
                    .toList();
            return matches.size() == 1 ? matches.get(0).getCode() : value;
        });
    }

    private static RequirementType type(String title) {
        String value = title.toUpperCase(Locale.ROOT);
        if (value.contains("GENERAL EDUCATION") || value.contains("GE-")) return RequirementType.GE;
        if (value.contains("MINOR")) return RequirementType.MINOR;
        if (value.contains("MAJOR")) return RequirementType.MAJOR;
        return RequirementType.ELECTIVE;
    }

    private static String fit(String value, int length, String label, List<String> warnings) {
        if (value == null || value.length() <= length) return value;
        warnings.add(label + " was shortened for the planner; the full text is saved in your report.");
        return value.substring(0, length);
    }
}
