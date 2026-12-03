package com.astroluxeon.usccourseplanner.planner;

import com.astroluxeon.usccourseplanner.model.enums.Term;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Builds a schedule for one published semester using completed/in-progress prerequisite credit. */
public class PlanGenerator {

    static final int ALTERNATIVES_PER_REQUIREMENT = 2;
    private static final double EPSILON = 1e-9;

    private final SectionFitter sectionFitter;

    public PlanGenerator() {
        this(new SectionFitter());
    }

    public PlanGenerator(SectionFitter sectionFitter) {
        this.sectionFitter = sectionFitter;
    }

    private record Selection(CatalogCourse course, OpenRequirement requirement,
                             List<String> alternatives, boolean addedAsPrerequisite) {
    }

    public GeneratedPlan generate(PlanningInput input, PlanOptions options) {
        PlanningPreferences prefs = input.preferences();
        Map<String, CatalogCourse> catalog = input.catalog();
        Set<String> done = new HashSet<>(input.completedCourseIds());
        done.addAll(input.inProgressCourseIds());
        List<PlanWarning> warnings = new ArrayList<>();

        Map<String, Selection> selected = selectCourses(input, catalog, done, warnings, options.startTerm());
        addMissingPrerequisites(selected, catalog, done, warnings);
        Map<String, List<String>> prereqsInPlan = prerequisitesInPlan(selected);
        removeCycles(selected, prereqsInPlan, warnings);
        Map<String, Integer> chain = chainLengths(prereqsInPlan);

        List<Integer> termCodes = List.of(options.startTerm());
        List<List<String>> courseIdsByTerm = pack(selected, prereqsInPlan, chain, termCodes, prefs, warnings, done);

        return new GeneratedPlan(fitSections(selected, courseIdsByTerm, termCodes, prefs, warnings), warnings);
    }

    // 1. Choose courses per requirement

    private Map<String, Selection> selectCourses(PlanningInput input, Map<String, CatalogCourse> catalog,
                                                 Set<String> done, List<PlanWarning> warnings, int termCode) {
        PlanningPreferences prefs = input.preferences();
        Map<String, Selection> selected = new LinkedHashMap<>();
        Set<String> reportedUnknown = new HashSet<>();

        // Fewest options first so flexible requirements can reuse picks.
        List<OpenRequirement> requirements = new ArrayList<>(input.requirements());
        requirements.sort(Comparator.comparingInt(r -> r.optionCourseIds().size()));

        for (OpenRequirement req : requirements) {
            if (req.coursesNeeded() == 0 && req.unitsNeeded() == null) {
                continue;
            }
            List<String> candidates = new ArrayList<>();
            for (String id : req.optionCourseIds()) {
                if (done.contains(id) || prefs.excludedCourseIds().contains(id)) {
                    continue;
                }
                if (!catalog.containsKey(id)) {
                    if (reportedUnknown.add(id)) {
                        warnings.add(new PlanWarning(PlanWarning.Kind.UNKNOWN_COURSE, id, req.requirementId(),
                                id + " is listed for " + req.name() + " but is not in the course catalog."));
                    }
                    continue;
                }
                if (catalog.get(id).sections().stream().anyMatch(s -> s.termCode() == termCode)) candidates.add(id);
            }
            candidates.sort(Comparator
                    .comparing((String id) -> !selected.containsKey(id))           // already in the plan first
                    .thenComparing(id -> !prefs.wantedCourseIds().contains(id))    // then courses the student wants
                    .thenComparingInt(id -> missingPrerequisites(id, catalog, done, new HashSet<>()))
                    .thenComparing(Comparator.naturalOrder()));

            int take = 0;
            double units = 0;
            while (take < candidates.size() && (take < req.coursesNeeded()
                    || (req.unitsNeeded() != null && units + EPSILON < req.unitsNeeded()))) {
                units += catalog.get(candidates.get(take++)).units();
            }
            List<String> chosen = candidates.subList(0, take);
            List<String> alternatives = List.copyOf(
                    candidates.subList(take, Math.min(take + ALTERNATIVES_PER_REQUIREMENT, candidates.size())));
            if (take < req.coursesNeeded()
                    || (req.unitsNeeded() != null && units + EPSILON < req.unitsNeeded())) {
                warnings.add(new PlanWarning(PlanWarning.Kind.REQUIREMENT_UNSATISFIABLE, null, req.requirementId(),
                        req.name() + " needs " + req.coursesNeeded() + " more course(s)"
                                + (req.unitsNeeded() == null ? "" : " totaling at least " + req.unitsNeeded() + " units")
                                + " but only " + take + " eligible option(s) totaling " + units
                                + " units remain after removing taken and excluded courses."));
            }
            for (String id : chosen) {
                selected.putIfAbsent(id, new Selection(catalog.get(id), req, alternatives, false));
            }
        }

        prefs.wantedCourseIds().stream().sorted().forEach(id -> {
            if (done.contains(id) || selected.containsKey(id) || prefs.excludedCourseIds().contains(id)) {
                return;
            }
            if (!catalog.containsKey(id)) {
                if (reportedUnknown.add(id)) {
                    warnings.add(new PlanWarning(PlanWarning.Kind.UNKNOWN_COURSE, id, null,
                            id + " was requested but is not in the course catalog."));
                }
                return;
            }
            if (catalog.get(id).sections().stream().noneMatch(s -> s.termCode() == termCode)) {
                warnings.add(new PlanWarning(PlanWarning.Kind.SECTION_DATA_UNAVAILABLE, id, null,
                        id + " has no published sections in the selected semester and was not scheduled."));
                return;
            }
            selected.put(id, new Selection(catalog.get(id), null, List.of(), false));
        });
        return selected;
    }

    private int missingPrerequisites(String id, Map<String, CatalogCourse> catalog, Set<String> done, Set<String> seen) {
        CatalogCourse course = catalog.get(id);
        if (course == null) {
            return 0;
        }
        int count = 0;
        for (String p : course.prerequisiteCourseIds()) {
            if (!done.contains(p) && seen.add(p)) {
                count += 1 + missingPrerequisites(p, catalog, done, seen);
            }
        }
        return count;
    }

    // 2. Add missing prerequisites

    private void addMissingPrerequisites(Map<String, Selection> selected, Map<String, CatalogCourse> catalog,
                                         Set<String> done, List<PlanWarning> warnings) {
        Deque<String> queue = new ArrayDeque<>(selected.keySet());
        while (!queue.isEmpty()) {
            String id = queue.poll();
            for (String p : selected.get(id).course().prerequisiteCourseIds()) {
                if (done.contains(p) || selected.containsKey(p)) {
                    continue;
                }
                CatalogCourse prereq = catalog.get(p);
                if (prereq == null) {
                    warnings.add(new PlanWarning(PlanWarning.Kind.PREREQUISITE_NOT_IN_CATALOG, id, null,
                            id + " requires " + p + ", which is not in the catalog. Check this prerequisite yourself."));
                    continue;
                }
                selected.put(p, new Selection(prereq, null, List.of(), true));
                queue.add(p);
            }
        }
    }

    // 3. Prerequisite order

    private Map<String, List<String>> prerequisitesInPlan(Map<String, Selection> selected) {
        Map<String, List<String>> graph = new LinkedHashMap<>();
        for (Map.Entry<String, Selection> e : selected.entrySet()) {
            graph.put(e.getKey(), e.getValue().course().prerequisiteCourseIds().stream()
                    .filter(selected::containsKey)
                    .toList());
        }
        return graph;
    }

    /** Kahn's algorithm; anything left over is in or behind a cycle. */
    private void removeCycles(Map<String, Selection> selected, Map<String, List<String>> graph,
                              List<PlanWarning> warnings) {
        Map<String, Integer> remainingPrereqs = new HashMap<>();
        Map<String, List<String>> dependents = new HashMap<>();
        for (Map.Entry<String, List<String>> e : graph.entrySet()) {
            remainingPrereqs.put(e.getKey(), e.getValue().size());
            for (String p : e.getValue()) {
                dependents.computeIfAbsent(p, k -> new ArrayList<>()).add(e.getKey());
            }
        }
        Deque<String> ready = new ArrayDeque<>();
        remainingPrereqs.forEach((id, n) -> {
            if (n == 0) {
                ready.add(id);
            }
        });
        Set<String> ordered = new HashSet<>();
        while (!ready.isEmpty()) {
            String id = ready.poll();
            ordered.add(id);
            for (String d : dependents.getOrDefault(id, List.of())) {
                if (remainingPrereqs.merge(d, -1, Integer::sum) == 0) {
                    ready.add(d);
                }
            }
        }
        List<String> cyclic = graph.keySet().stream().filter(id -> !ordered.contains(id)).sorted().toList();
        for (String id : cyclic) {
            warnings.add(new PlanWarning(PlanWarning.Kind.PREREQUISITE_CYCLE, id, null,
                    id + " is in, or depends on, a prerequisite cycle in the catalog data and was left out of the plan."));
            selected.remove(id);
            graph.remove(id);
        }
    }

    private Map<String, Integer> chainLengths(Map<String, List<String>> graph) {
        Map<String, List<String>> dependents = new HashMap<>();
        graph.forEach((id, prereqs) -> prereqs.forEach(
                p -> dependents.computeIfAbsent(p, k -> new ArrayList<>()).add(id)));
        Map<String, Integer> memo = new HashMap<>();
        for (String id : graph.keySet()) {
            chainLength(id, dependents, memo);
        }
        return memo;
    }

    private int chainLength(String id, Map<String, List<String>> dependents, Map<String, Integer> memo) {
        Integer known = memo.get(id);
        if (known != null) {
            return known;
        }
        int longest = 0;
        for (String d : dependents.getOrDefault(id, List.of())) {
            longest = Math.max(longest, chainLength(d, dependents, memo));
        }
        memo.put(id, longest + 1);
        return longest + 1;
    }

    // 4. Fill terms up to the unit cap

    private List<List<String>> pack(Map<String, Selection> selected, Map<String, List<String>> prereqsInPlan,
                                    Map<String, Integer> chain, List<Integer> termCodes,
                                    PlanningPreferences prefs, List<PlanWarning> warnings, Set<String> done) {
        double maxUnits = prefs.effectiveMaxUnits();
        double minUnits = prefs.effectiveMinUnits();
        Map<String, Integer> placedIn = new HashMap<>();
        List<List<String>> byTerm = new ArrayList<>();

        for (int i = 0; i < termCodes.size(); i++) {
            final int termIndex = i;
            Term term = TermCode.term(termCodes.get(i));
            List<String> eligible = selected.keySet().stream()
                    .filter(id -> !placedIn.containsKey(id))
                    .filter(id -> selected.get(id).course().offeredIn(term))
                    .filter(id -> selected.get(id).course().prerequisiteCourseIds().stream().allMatch(done::contains))
                    .filter(id -> prereqsInPlan.get(id).stream()
                            .allMatch(p -> placedIn.containsKey(p) && placedIn.get(p) < termIndex))
                    .sorted(Comparator.comparingInt((String id) -> chain.get(id)).reversed()
                            .thenComparing(id -> !prefs.wantedCourseIds().contains(id))
                            .thenComparing(Comparator.naturalOrder()))
                    .toList();

            List<String> thisTerm = new ArrayList<>();
            double units = 0;
            for (String id : eligible) {
                double u = selected.get(id).course().units();
                if (units + u <= maxUnits + EPSILON) {
                    thisTerm.add(id);
                    units += u;
                }
            }
            thisTerm.forEach(id -> placedIn.put(id, termIndex));
            byTerm.add(thisTerm);

            boolean workRemains = placedIn.size() < selected.size();
            if (units < minUnits - EPSILON && workRemains) {
                warnings.add(new PlanWarning(PlanWarning.Kind.BELOW_MIN_UNITS, null, null,
                        "Only " + formatUnits(units) + " units fit in term " + termCodes.get(i)
                                + " (minimum " + formatUnits(minUnits) + "); the rest wait on prerequisites or term availability."));
            }
        }

        selected.keySet().stream().filter(id -> !placedIn.containsKey(id)).sorted().forEach(id ->
                warnings.add(new PlanWarning(PlanWarning.Kind.NOT_SCHEDULED, id, requirementId(selected.get(id)),
                        id + " did not fit in the " + termCodes.size()
                                + " planned term(s) because of prerequisites, term availability, or the unit limit.")));
        return byTerm;
    }

    // 5. Pick sections, one term per thread

    private List<PlannedTerm> fitSections(Map<String, Selection> selected, List<List<String>> courseIdsByTerm,
                                          List<Integer> termCodes, PlanningPreferences prefs,
                                          List<PlanWarning> warnings) {
        List<PlannedTerm> terms = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<SectionFitter.Result>> futures = new ArrayList<>();
            for (int i = 0; i < termCodes.size(); i++) {
                final int termCode = termCodes.get(i);
                final List<CatalogCourse> courses = courseIdsByTerm.get(i).stream()
                        .map(id -> selected.get(id).course())
                        .toList();
                futures.add(pool.submit(() -> sectionFitter.fit(courses, termCode, prefs)));
            }
            for (int i = 0; i < termCodes.size(); i++) {
                SectionFitter.Result fit = futures.get(i).get();
                warnings.addAll(fit.warnings());
                int termCode = termCodes.get(i);
                List<PlannedCourse> courses = courseIdsByTerm.get(i).stream()
                        .filter(fit.sectionIdsByCourse()::containsKey)
                        .map(id -> toPlannedCourse(selected.get(id), fit.sectionIdsByCourse().getOrDefault(id, List.of())))
                        .toList();
                double total = courses.stream().mapToDouble(PlannedCourse::units).sum();
                if (total + EPSILON < prefs.effectiveMinUnits()) warnings.add(new PlanWarning(PlanWarning.Kind.BELOW_MIN_UNITS,
                        null, null, "Only " + formatUnits(total) + " units have complete, conflict-free sections in the selected semester."));
                terms.add(new PlannedTerm(termCode, TermCode.term(termCode), TermCode.year(termCode), courses, total));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Plan generation was interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Section fitting failed", e.getCause());
        }
        return terms;
    }

    private PlannedCourse toPlannedCourse(Selection s, List<String> sectionIds) {
        OpenRequirement req = s.requirement();
        return new PlannedCourse(
                s.course().courseId(),
                s.course().name(),
                s.course().units(),
                req == null ? null : req.requirementId(),
                req == null ? null : req.name(),
                req == null ? null : req.type(),
                s.addedAsPrerequisite(),
                sectionIds,
                s.alternatives());
    }

    private static String requirementId(Selection s) {
        return s.requirement() == null ? null : s.requirement().requirementId();
    }

    private static String formatUnits(double units) {
        return units == Math.floor(units) ? String.valueOf((long) units) : String.valueOf(units);
    }
}
