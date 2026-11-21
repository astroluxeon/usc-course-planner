package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import com.astroluxeon.usccourseplanner.model.RecordCourse;
import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PrerequisiteServiceTest {
    private final PrerequisiteService service = new PrerequisiteService();
    private final AcademicRecord record = new AcademicRecord("CS", null, List.of(
            new RecordCourse("CSCI-104", CourseStatus.COMPLETED),
            new RecordCourse("CSCI-170", CourseStatus.TRANSFERRED),
            new RecordCourse("CSCI-201", CourseStatus.INPROGRESS)), List.of());

    @Test
    void allowsNewCoursesWithoutPrerequisites() {
        assertTrue(service.evaluate(new AcademicRecord(), "CSCI-103", List.of()).isEligible());
    }

    @Test
    void completedAndTransferredCoursesSatisfyEveryListedPrerequisite() {
        var result = service.evaluate(record, "CSCI-270", List.of("CSCI-104", "CSCI-170"));
        assertTrue(result.isEligible());
        assertNull(result.recordedStatus());
        assertTrue(result.missingPrerequisiteCourseIds().isEmpty());
    }

    @Test
    void reportsAllMissingPrerequisitesAndRequiresAllOfThem() {
        var result = service.evaluate(record, "CSCI-999", List.of("CSCI-104", "CSCI-350", "CSCI-356"));
        assertFalse(result.isEligible());
        assertEquals(Set.of("CSCI-350", "CSCI-356"), result.missingPrerequisiteCourseIds());
    }

    @Test
    void assumesInProgressPrerequisitesWillPassUnlessExplicitlyDisabled() {
        var projected = service.evaluate(record, "CSCI-356", List.of("CSCI-201"));
        assertTrue(projected.isEligible());
        assertTrue(projected.missingPrerequisiteCourseIds().isEmpty());
        assertEquals(projected, service.evaluate(record, "CSCI-356", List.of("CSCI-201"), true));

        var conservative = service.evaluate(record, "CSCI-356", List.of("CSCI-201"), false);
        assertFalse(conservative.isEligible());
        assertEquals(Set.of("CSCI-201"), conservative.missingPrerequisiteCourseIds());

        var stillMissing = service.evaluate(record, "CSCI-999", List.of("CSCI-201", "CSCI-350"));
        assertFalse(stillMissing.isEligible());
        assertEquals(Set.of("CSCI-350"), stillMissing.missingPrerequisiteCourseIds());
        assertEquals(Set.of("CSCI-201"), record.getInProgressCourseIds());
    }

    @Test
    void excludesAllRecordedCoursesEvenWhenTheirPrerequisitesAreSatisfied() {
        for (RecordCourse course : record.getCourses()) {
            var result = service.evaluate(record, course.getCourseId(), List.of());
            assertFalse(result.isEligible());
            assertEquals(course.getCourseStatus(), result.recordedStatus());
        }
    }

    @Test
    void proposedCoursesCannotSatisfyOtherProposedCoursesPrerequisites() {
        Map<String, List<String>> catalog = Map.of(
                "CSCI-270", List.of("CSCI-104", "CSCI-170"),
                "CSCI-570", List.of("CSCI-270"),
                "CSCI-356", List.of("CSCI-201"),
                "CSCI-104", List.of());

        assertEquals(Set.of("CSCI-270", "CSCI-356"), service.getEligibleCourseIds(record, catalog));
        assertEquals(Set.of("CSCI-270"), service.getEligibleCourseIds(record, catalog, false));
        assertEquals(Set.of("CSCI-270", "CSCI-356"), service.getEligibleCourseIds(record, catalog, true));
    }

    @Test
    void selfReferencesAndCyclesRemainBlockedWithoutRecursion() {
        assertEquals(Set.of(), service.getEligibleCourseIds(new AcademicRecord(), Map.of(
                "A", List.of("B"), "B", List.of("A"), "C", List.of("C"))));
    }

    @Test
    void missingPrerequisiteMetadataIsNotTreatedAsAnEmptyList() {
        assertThrows(NullPointerException.class, () -> service.evaluate(record, "CSCI-270", null));
        Map<String, List<String>> unknown = new LinkedHashMap<>();
        unknown.put("CSCI-270", null);
        assertThrows(NullPointerException.class, () -> service.getEligibleCourseIds(record, unknown));
        assertThrows(IllegalArgumentException.class,
                () -> service.evaluate(record, "CSCI-270", List.of(" ")));
        assertThrows(IllegalArgumentException.class, () -> service.evaluate(record, " ", List.of()));
    }

    @Test
    void usesExactCanonicalCourseIdsIncludingSuffixes() {
        AcademicRecord suffixed = new AcademicRecord("CS", null,
                List.of(new RecordCourse("CSCI-104L", CourseStatus.COMPLETED)), List.of());
        assertFalse(service.evaluate(suffixed, "CSCI-270", List.of("CSCI-104")).isEligible());
        assertTrue(service.evaluate(suffixed, "CSCI-270", List.of("CSCI-104L")).isEligible());
    }
}
