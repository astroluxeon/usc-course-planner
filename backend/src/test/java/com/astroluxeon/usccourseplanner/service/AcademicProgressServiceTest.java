package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import com.astroluxeon.usccourseplanner.model.RecordCourse;
import com.astroluxeon.usccourseplanner.model.Requirement;
import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AcademicProgressServiceTest {
    private final AcademicProgressService service = new AcademicProgressService(new PrerequisiteService());

    private AcademicRecord parsedRecord() {
        return new AcademicRecord("Computer Science", "Mathematics", List.of(
                new RecordCourse("CSCI-104", CourseStatus.COMPLETED),
                new RecordCourse("CSCI-170", CourseStatus.TRANSFERRED),
                new RecordCourse("CSCI-201", CourseStatus.INPROGRESS)), List.of(
                new Requirement(RequirementType.MAJOR, "Core", 2,
                        List.of("CSCI-104", "CSCI-270", "CSCI-356", "CSCI-201")),
                new Requirement(RequirementType.MAJOR, "Technical elective", 1,
                        List.of("CSCI-356", "CSCI-350")),
                new Requirement(RequirementType.MINOR, "Math", 1, List.of("MATH-225")),
                new Requirement(RequirementType.GE, "Unresolved GE options", 1, List.of())));
    }

    @Test
    void keepsAlternativeGroupsCountsAndRequirementCategoriesIntact() {
        AcademicRecord record = parsedRecord();

        assertEquals(Set.of("CSCI-270", "CSCI-356", "CSCI-350", "MATH-225"),
                service.getRemainingRequiredCourseIds(record));
        assertEquals(4, record.getRequired().size());
        assertEquals(RequirementType.MINOR, record.getRequired().get(2).getRequirementType());
        assertEquals(RequirementType.GE, record.getRequired().get(3).getRequirementType());
        // Completed work is already reflected in the parser's outstanding count.
        assertEquals(2, record.getRequired().getFirst().getCoursesNeeded());
    }

    @Test
    void filtersRequiredOptionsByKnownCatalogDataAndPrerequisiteEligibility() {
        AcademicRecord record = parsedRecord();
        Map<String, List<String>> catalog = Map.of(
                "CSCI-270", List.of("CSCI-104", "CSCI-170"),
                "CSCI-356", List.of("CSCI-201"),
                "CSCI-350", List.of("CSCI-270"),
                "HIST-101", List.of());

        // MATH-225 has no catalog data; HIST-101 is eligible but not a requirement option.
        assertEquals(Set.of("CSCI-270", "CSCI-356"), service.getEligibleRequiredCourseIds(record, catalog));
        assertEquals(Set.of("CSCI-270"), service.getEligibleRequiredCourseIds(record, catalog, false));
        assertEquals(Set.of("CSCI-270", "CSCI-356"),
                service.getEligibleRequiredCourseIds(record, catalog, true));
        assertEquals(Set.of("CSCI-201"), record.getInProgressCourseIds());
        assertEquals(2, record.getRequired().getFirst().getCoursesNeeded());
    }

    @Test
    void retainsAllAlternativesRatherThanChoosingAPlanOrDoubleCountingSharedOptions() {
        AcademicRecord record = new AcademicRecord("CS", null, List.of(), List.of(
                new Requirement(RequirementType.MAJOR, "Pick one", 1, List.of("A", "B")),
                new Requirement(RequirementType.ELECTIVE, "Pick another", 1, List.of("B", "C"))));

        assertEquals(Set.of("A", "B", "C"), service.getEligibleRequiredCourseIds(record,
                Map.of("A", List.of(), "B", List.of(), "C", List.of())));
        assertEquals(2, record.getRequired().size());
    }

    @Test
    void handlesEmptyRecordsWithoutInventingRequirementsOrCandidates() {
        assertTrue(service.getRemainingRequiredCourseIds(new AcademicRecord()).isEmpty());
        assertTrue(service.getEligibleRequiredCourseIds(new AcademicRecord(), Map.of()).isEmpty());
        assertTrue(service.getEligibleRequiredCourseIds(parsedRecord(), Map.of()).isEmpty());
    }

    @Test
    void reflectsAnUpdatedParsedRecordWithoutCachingStaleEligibility() {
        AcademicRecord record = new AcademicRecord();
        record.setRequired(List.of(new Requirement(RequirementType.MAJOR, "Core", 1, List.of("CSCI-201"))));
        Map<String, List<String>> catalog = Map.of("CSCI-201", List.of("CSCI-104"));
        assertTrue(service.getEligibleRequiredCourseIds(record, catalog).isEmpty());

        record.setCourses(List.of(new RecordCourse("CSCI-104", CourseStatus.COMPLETED)));
        assertEquals(Set.of("CSCI-201"), service.getEligibleRequiredCourseIds(record, catalog));

        record.setCourses(List.of(new RecordCourse("CSCI-104", CourseStatus.COMPLETED),
                new RecordCourse("CSCI-201", CourseStatus.INPROGRESS)));
        assertTrue(service.getEligibleRequiredCourseIds(record, catalog).isEmpty());
    }
}
