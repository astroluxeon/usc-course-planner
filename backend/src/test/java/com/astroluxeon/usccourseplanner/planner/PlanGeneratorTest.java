package com.astroluxeon.usccourseplanner.planner;

import static com.astroluxeon.usccourseplanner.planner.Fixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PlanGeneratorTest {

    private final PlanGenerator generator = new PlanGenerator();

    @Test
    void unitRequirementChoosesEnoughUnitsInsteadOfTreatingUnitsAsACourseCount() {
        var catalog = catalog(course("A", 2), course("B", 3), course("C", 4), course("D", 4));
        var req = new OpenRequirement("R", "Technical electives", RequirementType.MAJOR,
                List.of("A", "B", "C", "D"), 1, 8.0);
        var plan = generator.generate(input(catalog, List.of(req)), new PlanOptions(SPRING_2027, 1));
        assertEquals(Set.of("A", "B", "C"), Set.copyOf(idsIn(plan.terms().getFirst())));
        assertFalse(hasWarning(plan, PlanWarning.Kind.REQUIREMENT_UNSATISFIABLE, null));
    }

    @Test
    void insufficientUnitOptionsProduceARequirementWarning() {
        var req = new OpenRequirement("R", "Technical electives", RequirementType.MAJOR, List.of("A"), 1, 8.0);
        var plan = generator.generate(input(catalog(course("A")), List.of(req)), new PlanOptions(SPRING_2027, 1));
        assertTrue(hasWarning(plan, PlanWarning.Kind.REQUIREMENT_UNSATISFIABLE, null));
    }

    private static List<String> idsIn(PlannedTerm term) {
        return term.courses().stream().map(PlannedCourse::courseId).toList();
    }

    private static boolean hasWarning(GeneratedPlan plan, PlanWarning.Kind kind, String courseId) {
        return plan.warnings().stream().anyMatch(w -> w.kind() == kind
                && (courseId == null || courseId.equals(w.courseId())));
    }

    @Test
    void onlyCurrentlyEligiblePartOfPrerequisiteChainIsScheduled() {
        var catalog = catalog(course("A"), course("B", "A"), course("C", "B"));
        var plan = generator.generate(input(catalog, List.of(req("R", 3, "A", "B", "C"))),
                new PlanOptions(SPRING_2027, 1));

        assertEquals(List.of("A"), idsIn(plan.terms().get(0)));
        assertEquals(1, plan.terms().size());
        assertTrue(hasWarning(plan, PlanWarning.Kind.NOT_SCHEDULED, "B"));
        assertTrue(hasWarning(plan, PlanWarning.Kind.NOT_SCHEDULED, "C"));
    }

    @Test
    void courseAndItsPrerequisiteAreNeverInTheSameTerm() {
        var catalog = catalog(course("TEST101"), course("TEST201", "TEST101"));
        var plan = generator.generate(input(catalog, List.of(req("R", 2, "TEST101", "TEST201"))),
                new PlanOptions(SPRING_2027, 1));

        assertEquals(List.of("TEST101"), idsIn(plan.terms().get(0)));
        assertTrue(hasWarning(plan, PlanWarning.Kind.NOT_SCHEDULED, "TEST201"));
    }

    @Test
    void unitLimitIsRespected() {
        var catalog = catalog(course("A"), course("B"), course("C"), course("D"), course("E"), course("F"));
        var plan = generator.generate(input(catalog, List.of(req("R", 6, "A", "B", "C", "D", "E", "F"))),
                new PlanOptions(SPRING_2027, 1));

        assertEquals(16, plan.terms().get(0).totalUnits()); // 4 x 4 units under the default 18 max
        assertTrue(hasWarning(plan, PlanWarning.Kind.NOT_SCHEDULED, null));
    }

    @Test
    void completedAndInProgressCoursesSatisfyPrerequisites() {
        var catalog = catalog(course("TEST101"), course("TEST201", "TEST101"), course("TEST301", "TEST201"));
        var in = new PlanningInput(Set.of("TEST101"), Set.of("TEST201"),
                List.of(req("R", 1, "TEST101", "TEST201", "TEST301")), catalog, null);
        var plan = generator.generate(in, new PlanOptions(SPRING_2027, 1));

        assertEquals(List.of("TEST301"), idsIn(plan.terms().get(0)));
        assertTrue(plan.warnings().isEmpty() || !hasWarning(plan, PlanWarning.Kind.NOT_SCHEDULED, null));
    }

    @Test
    void missingPrerequisiteIsAddedAndMarked() {
        var catalog = catalog(course("A"), course("B", "A"));
        var plan = generator.generate(input(catalog, List.of(req("R", 1, "B"))), new PlanOptions(SPRING_2027, 1));

        PlannedCourse a = plan.terms().get(0).courses().get(0);
        assertEquals("A", a.courseId());
        assertTrue(a.addedAsPrerequisite());
        assertNull(a.requirementId());
        assertTrue(hasWarning(plan, PlanWarning.Kind.NOT_SCHEDULED, "B"));
    }

    @Test
    void requirementWithOptionsGivesTwoAlternativesAndPrefersWantedCourses() {
        var catalog = catalog(course("A"), course("B"), course("C"), course("D"));
        var prefs = new PlanningPreferences(null, null, null, null, null, Set.of("C"), Set.of("A"), null);
        var in = new PlanningInput(Set.of(), Set.of(), List.of(req("GE", 1, "A", "B", "C", "D")), catalog, prefs);
        var plan = generator.generate(in, new PlanOptions(SPRING_2027, 1));

        PlannedCourse picked = plan.terms().get(0).courses().get(0);
        assertEquals("C", picked.courseId());                       // wanted wins
        assertEquals(List.of("B", "D"), picked.alternativeCourseIds()); // excluded A never appears
    }

    @Test
    void optionWithFewerMissingPrerequisitesIsPreferred() {
        var catalog = catalog(course("BASE"), course("DEEP", "BASE"), course("FLAT"));
        var plan = generator.generate(input(catalog, List.of(req("R", 1, "DEEP", "FLAT"))),
                new PlanOptions(SPRING_2027, 1));

        assertEquals(List.of("FLAT"), idsIn(plan.terms().get(0)));
    }

    @Test
    void courseWithoutPublishedSectionsIsNotPreviewed() {
        var catalog = catalog(course("FALLONLY", 4, Set.of(Term.FALL), List.of()));
        var plan = generator.generate(input(catalog, List.of(req("R", 1, "FALLONLY"))),
                new PlanOptions(SPRING_2027, 1));

        assertTrue(plan.terms().get(0).courses().isEmpty());
        assertEquals(1, plan.terms().size());
        assertTrue(hasWarning(plan, PlanWarning.Kind.REQUIREMENT_UNSATISFIABLE, null));
    }

    @Test
    void prerequisiteCycleIsDroppedWithWarning() {
        var catalog = catalog(course("X", "Y"), course("Y", "X"), course("OK"));
        var plan = generator.generate(input(catalog, List.of(req("R", 3, "X", "Y", "OK"))),
                new PlanOptions(SPRING_2027, 1));

        assertEquals(List.of("OK"), idsIn(plan.terms().get(0)));
        assertTrue(hasWarning(plan, PlanWarning.Kind.PREREQUISITE_CYCLE, "X"));
        assertTrue(hasWarning(plan, PlanWarning.Kind.PREREQUISITE_CYCLE, "Y"));
    }

    @Test
    void longestChainIsScheduledFirst() {
        // Two courses per term; A starts the longest chain.
        var catalog = catalog(course("A"), course("B", "A"), course("C", "B"), course("Z1"), course("Z2"));
        var prefs = new PlanningPreferences(8.0, 8.0, null, null, null, null, null, null);
        var in = new PlanningInput(Set.of(), Set.of(), List.of(req("R", 5, "A", "B", "C", "Z1", "Z2")), catalog, prefs);
        var plan = generator.generate(in, new PlanOptions(SPRING_2027, 1));

        assertTrue(idsIn(plan.terms().get(0)).contains("A"));
        assertFalse(idsIn(plan.terms().get(0)).contains("C"));
        assertTrue(hasWarning(plan, PlanWarning.Kind.NOT_SCHEDULED, "C"));
    }

    @Test
    void impossibleRequirementAndUnknownCourseAreFlagged() {
        var catalog = catalog(course("A"));
        var plan = generator.generate(input(catalog, List.of(req("R", 2, "A", "GHOST"))),
                new PlanOptions(SPRING_2027, 1));

        assertTrue(hasWarning(plan, PlanWarning.Kind.UNKNOWN_COURSE, "GHOST"));
        assertTrue(hasWarning(plan, PlanWarning.Kind.REQUIREMENT_UNSATISFIABLE, null));
    }

    @Test
    void sharedCourseSatisfiesTwoRequirementsOnce() {
        var catalog = catalog(course("SHARED"), course("OTHER"));
        var plan = generator.generate(input(catalog, List.of(
                        req("R1", 1, "SHARED"), req("R2", 1, "OTHER", "SHARED"))),
                new PlanOptions(SPRING_2027, 1));

        assertEquals(List.of("SHARED"), idsIn(plan.terms().get(0)));
    }

    @Test
    void invalidUnitPreferencesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new PlanningPreferences(20.0, null, null, null, null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new PlanOptions(SPRING_2027, 0));
        assertThrows(IllegalArgumentException.class, () -> new PlanOptions(20275, 1));
    }

    @Test
    void unitLimitsAreClampedToFloorAndCap() {
        var prefs = new PlanningPreferences(2.0, 30.0, null, null, null, null, null, null);
        assertEquals(8, prefs.effectiveMinUnits());
        assertEquals(22, prefs.effectiveMaxUnits());
    }

    @Test
    void sampleDataProducesAPlanWithSections() {
        var plan = generator.generate(new SamplePlanningInputSource().load(null), new PlanOptions(SPRING_2027, 1));

        PlannedTerm first = plan.terms().get(0);
        assertFalse(first.courses().isEmpty());
        assertTrue(first.totalUnits() <= 18);
        assertTrue(first.courses().stream().allMatch(c -> !c.sectionIds().isEmpty()),
                "every spring 2027 sample course has sections: " + plan.warnings());
        PlannedCourse core = first.courses().stream()
                .filter(c -> "CSCI-CORE".equals(c.requirementId())).findFirst().orElseThrow();
        assertEquals(List.of(), core.alternativeCourseIds()); // all available core choices are already needed
        assertEquals(1, plan.terms().size());
    }

    @Test
    void multipleSemesterPreviewsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PlanOptions(SPRING_2027, 2));
        assertEquals(Term.SPRING, TermCode.term(20271));
    }

    @Test
    void generatorIsSafeToCallFromManyThreads() throws Exception {
        var input = new SamplePlanningInputSource().load(null);
        var expected = generator.generate(input, new PlanOptions(SPRING_2027, 1));
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            var futures = new java.util.ArrayList<java.util.concurrent.Future<GeneratedPlan>>();
            for (int i = 0; i < 32; i++) {
                futures.add(pool.submit(() -> generator.generate(input, new PlanOptions(SPRING_2027, 1))));
            }
            for (var f : futures) {
                assertEquals(expected, f.get());
            }
        }
    }
}
