package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AcademicRecordTest {
    @Test
    void representsParsedMajorMinorAndSeparateCourseStatuses() {
        AcademicRecord record = new AcademicRecord("Computer Science", "Mathematics", List.of(
                new RecordCourse("CSCI-104", CourseStatus.COMPLETED),
                new RecordCourse("CSCI-201", CourseStatus.INPROGRESS),
                new RecordCourse("MATH-125", CourseStatus.TRANSFERRED)), List.of());

        assertEquals("Computer Science", record.getMajor());
        assertEquals("Mathematics", record.getMinor());
        assertEquals(Set.of("CSCI-104"), record.getCompletedCourseIds());
        assertEquals(Set.of("CSCI-201"), record.getInProgressCourseIds());
        assertEquals(Set.of("MATH-125"), record.getTransferredCourseIds());
    }

    @Test
    void defaultsToAnEmptyRecordAndAllowsParserToPopulateIt() {
        AcademicRecord record = new AcademicRecord();
        assertTrue(record.getCourses().isEmpty());
        assertTrue(record.getRequired().isEmpty());

        record.setMajor("Computer Science");
        record.setMinor(null);
        record.setCourses(List.of(new RecordCourse("CSCI-103", CourseStatus.COMPLETED)));
        record.setRequired(List.of(new Requirement(RequirementType.MAJOR, "Core", 1, List.of("CSCI-104"))));

        assertEquals("Computer Science", record.getMajor());
        assertNull(record.getMinor());
        assertEquals(Set.of("CSCI-103"), record.getCompletedCourseIds());
        assertEquals(1, record.getRequired().size());
    }

    @Test
    void ownsSnapshotsOfParsedCollections() {
        var courses = new ArrayList<>(List.of(new RecordCourse("CSCI-104", CourseStatus.COMPLETED)));
        var options = new ArrayList<>(List.of("CSCI-270", "CSCI-356", "CSCI-270"));
        Requirement requirement = new Requirement(RequirementType.MAJOR, "Choose two", 2, options);
        var requirements = new ArrayList<>(List.of(requirement));
        AcademicRecord record = new AcademicRecord("CS", null, courses, requirements);

        courses.clear();
        options.clear();
        requirements.clear();

        assertEquals(1, record.getCourses().size());
        assertEquals(List.of("CSCI-270", "CSCI-356"), record.getRequired().getFirst().getCourseOptions());
        assertThrows(UnsupportedOperationException.class, () -> record.getCourses().clear());
        assertThrows(UnsupportedOperationException.class, () -> record.getRequired().clear());
        assertThrows(UnsupportedOperationException.class, () -> requirement.getCourseOptions().clear());
    }

    @Test
    void rejectsAmbiguousDuplicateStatusesWithoutReplacingThePreviousSnapshot() {
        AcademicRecord record = new AcademicRecord();
        record.setCourses(List.of(new RecordCourse("CSCI-104", CourseStatus.COMPLETED)));

        assertThrows(IllegalArgumentException.class, () -> record.setCourses(List.of(
                new RecordCourse("CSCI-201", CourseStatus.COMPLETED),
                new RecordCourse("CSCI-201", CourseStatus.INPROGRESS))));
        assertEquals(Set.of("CSCI-104"), record.getCompletedCourseIds());
    }

    @Test
    void rejectsInvalidParsedCourseData() {
        assertThrows(IllegalArgumentException.class, () -> new RecordCourse(" ", CourseStatus.COMPLETED));
        assertThrows(IllegalArgumentException.class, () -> new RecordCourse(null, CourseStatus.COMPLETED));
        assertThrows(NullPointerException.class, () -> new RecordCourse("CSCI-104", null));
        assertThrows(NullPointerException.class, () -> new AcademicRecord().setCourses(null));
        assertThrows(NullPointerException.class, () -> new AcademicRecord().setRequired(null));
    }

    @Test
    void rejectsInvalidRequirementsButKeepsUnresolvedRequirementsVisible() {
        assertThrows(IllegalArgumentException.class,
                () -> new Requirement(RequirementType.MAJOR, "Core", 0, List.of("CSCI-104")));
        assertThrows(IllegalArgumentException.class,
                () -> new Requirement(RequirementType.MAJOR, "Core", -1, List.of("CSCI-104")));
        assertThrows(IllegalArgumentException.class,
                () -> new Requirement(RequirementType.MAJOR, "Core", 1, List.of(" ")));
        assertThrows(NullPointerException.class,
                () -> new Requirement(RequirementType.MAJOR, "Core", 1, null));
        assertThrows(NullPointerException.class,
                () -> new Requirement(null, "Core", 1, List.of("CSCI-104")));

        // A broad or incompletely resolved STARS group must not silently become fulfilled.
        Requirement unresolved = new Requirement(RequirementType.ELECTIVE, "Elective", 2, List.of());
        assertEquals(2, unresolved.getCoursesNeeded());
        assertTrue(unresolved.getCourseOptions().isEmpty());
    }
}
