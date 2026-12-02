package com.astroluxeon.usccourseplanner.planner;

import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Picks conflict-free sections for one term; stateless so terms can run in parallel. */
public class SectionFitter {

    static final int MAX_BUNDLES_PER_COURSE = 200;
    static final long MAX_SEARCH_STEPS = 200_000;

    public record Result(Map<String, List<String>> sectionIdsByCourse, List<PlanWarning> warnings) {
    }

    public Result fit(List<CatalogCourse> courses, int termCode, PlanningPreferences prefs) {
        List<PlanWarning> warnings = new ArrayList<>();
        List<String> courseIds = new ArrayList<>();
        List<List<List<CourseSection>>> options = new ArrayList<>();

        for (CatalogCourse course : courses) {
            List<CourseSection> inTerm = course.sections().stream()
                    .filter(s -> s.termCode() == termCode)
                    .toList();
            if (inTerm.isEmpty()) {
                warnings.add(new PlanWarning(PlanWarning.Kind.SECTION_DATA_UNAVAILABLE, course.courseId(), null,
                        "No sections of " + course.courseId() + " are loaded for term " + termCode
                                + ". This course is tentative until its schedule is available."));
                continue;
            }
            List<List<CourseSection>> bundles = bundles(inTerm).stream()
                    .filter(b -> !conflicts(meetings(b)))
                    .toList();
            if (bundles.isEmpty()) {
                warnings.add(new PlanWarning(PlanWarning.Kind.NO_CONFLICT_FREE_SECTIONS, course.courseId(), null,
                        course.courseId() + " has no combination of sections that avoids overlapping itself."));
                continue;
            }
            List<List<CourseSection>> available = bundles.stream()
                    .filter(b -> meetings(b).stream().noneMatch(m -> prefs.unavailableTimes().stream().anyMatch(m::overlaps)))
                    .toList();
            if (available.isEmpty()) {
                warnings.add(new PlanWarning(PlanWarning.Kind.NO_CONFLICT_FREE_SECTIONS, course.courseId(), null,
                        "Every section of " + course.courseId() + " conflicts with your unavailable times."));
                continue;
            }
            List<List<CourseSection>> preferred = available.stream()
                    .filter(b -> fitsPreferences(b, prefs))
                    .toList();
            if (preferred.isEmpty()) {
                warnings.add(new PlanWarning(PlanWarning.Kind.PREFERENCES_RELAXED, course.courseId(), null,
                        "Every available section of " + course.courseId() + " falls on a preferred day off or outside your preferred hours."));
                preferred = available;
            }
            courseIds.add(course.courseId());
            options.add(preferred);
        }

        // Fewest choices first: hardest to place.
        Integer[] order = new Integer[courseIds.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, Comparator.comparingInt(i -> options.get(i).size()));
        List<List<List<CourseSection>>> ordered = new ArrayList<>();
        for (int i : order) {
            ordered.add(options.get(i));
        }

        Search search = new Search(ordered);
        search.run(0, 0, new ArrayList<>());

        Map<String, List<String>> chosen = new HashMap<>();
        for (int k = 0; k < order.length; k++) {
            String courseId = courseIds.get(order[k]);
            int bundleIndex = search.best[k];
            if (bundleIndex < 0) {
                warnings.add(new PlanWarning(PlanWarning.Kind.NO_CONFLICT_FREE_SECTIONS, courseId, null,
                        "Every section of " + courseId + " conflicts with another course in this term."));
            } else {
                chosen.put(courseId, ordered.get(k).get(bundleIndex).stream().map(CourseSection::sectionId).toList());
            }
        }
        return new Result(chosen, warnings);
    }

    /** One section per type (lecture, lab, ...) the course offers. */
    static List<List<CourseSection>> bundles(List<CourseSection> sections) {
        Map<SectionType, List<CourseSection>> byType = new EnumMap<>(SectionType.class);
        for (CourseSection s : sections) {
            byType.computeIfAbsent(s.type(), t -> new ArrayList<>()).add(s);
        }
        List<List<CourseSection>> result = new ArrayList<>();
        result.add(List.of());
        for (List<CourseSection> group : byType.values()) {
            List<List<CourseSection>> next = new ArrayList<>();
            for (List<CourseSection> partial : result) {
                for (CourseSection s : group) {
                    if (next.size() >= MAX_BUNDLES_PER_COURSE) {
                        break;
                    }
                    List<CourseSection> extended = new ArrayList<>(partial);
                    extended.add(s);
                    next.add(extended);
                }
            }
            result = next;
        }
        return result;
    }

    static boolean fitsPreferences(List<CourseSection> bundle, PlanningPreferences prefs) {
        for (MeetingSlot m : meetings(bundle)) {
            if (m.isTba()) {
                continue;
            }
            if (!Collections.disjoint(m.days(), prefs.noClassesOn())) {
                return false;
            }
            if (prefs.preferredStart() != null && m.start().isBefore(prefs.preferredStart())) {
                return false;
            }
            if (prefs.preferredEnd() != null && m.end().isAfter(prefs.preferredEnd())) {
                return false;
            }
            for (MeetingSlot blocked : prefs.unavailableTimes()) {
                if (m.overlaps(blocked)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static List<MeetingSlot> meetings(List<CourseSection> bundle) {
        List<MeetingSlot> all = new ArrayList<>();
        for (CourseSection s : bundle) {
            all.addAll(s.meetings());
        }
        return all;
    }

    private static boolean conflicts(List<MeetingSlot> slots) {
        for (int i = 0; i < slots.size(); i++) {
            for (int j = i + 1; j < slots.size(); j++) {
                if (slots.get(i).overlaps(slots.get(j))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean conflictsWith(List<MeetingSlot> used, List<MeetingSlot> candidate) {
        for (MeetingSlot a : candidate) {
            for (MeetingSlot b : used) {
                if (a.overlaps(b)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Backtracking that maximizes how many courses get sections. */
    private static final class Search {
        private final List<List<List<CourseSection>>> options;
        private final int[] current;
        private final int[] best;
        private int bestCount = -1;
        private long steps = 0;

        Search(List<List<List<CourseSection>>> options) {
            this.options = options;
            this.current = new int[options.size()];
            this.best = new int[options.size()];
            Arrays.fill(best, -1);
        }

        void run(int i, int assigned, List<MeetingSlot> used) {
            int n = options.size();
            if (++steps > MAX_SEARCH_STEPS || bestCount == n) {
                return;
            }
            if (assigned + (n - i) <= bestCount) {
                return; // cannot beat the best assignment found so far
            }
            if (i == n) {
                bestCount = assigned;
                System.arraycopy(current, 0, best, 0, n);
                return;
            }
            List<List<CourseSection>> bundles = options.get(i);
            for (int b = 0; b < bundles.size(); b++) {
                List<MeetingSlot> slots = meetings(bundles.get(b));
                if (conflictsWith(used, slots)) {
                    continue;
                }
                current[i] = b;
                used.addAll(slots);
                run(i + 1, assigned + 1, used);
                used.subList(used.size() - slots.size(), used.size()).clear();
                if (bestCount == n) {
                    return;
                }
            }
            current[i] = -1; // leave this course without sections
            run(i + 1, assigned, used);
        }
    }
}
