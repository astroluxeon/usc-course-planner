package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for validation on the entities Person 1 maps. No database.
 * (Unit-limit rules for preferences live in PreferencesNormalizer and its tests.)
 */
class DomainRulesTest {

    final UUID user = UUID.randomUUID();

    @Test
    void planNameIsRequiredAndTrimmed() {
        Plan plan = new Plan(user, "  Spring draft  ", Term.SPRING, 2027);
        assertThat(plan.getName()).isEqualTo("Spring draft");
        assertThat(plan.isOwnedBy(user)).isTrue();
        assertThat(plan.isOwnedBy(UUID.randomUUID())).isFalse();
        assertThatThrownBy(() -> plan.setName(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> plan.setName("x".repeat(65))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void requirementValidatesItsInput() {
        assertThatThrownBy(() -> new Requirement(RequirementType.GE, "GE-A", 0, List.of("ARTS 101")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Requirement(null, "GE-A", 1, List.of("ARTS 101")))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Requirement(RequirementType.GE, "GE-A", 1, List.of(" ")))
                .isInstanceOf(IllegalArgumentException.class);

        Requirement r = new Requirement(RequirementType.MAJOR, "Pick one", 1, List.of("CSCI 270", "CSCI 310", "CSCI 270"));
        assertThat(r.getCourseOptions()).containsExactly("CSCI 270", "CSCI 310");
        assertThatThrownBy(() -> r.getCourseOptions().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void academicRecordRejectsDuplicateCoursesAndIsReadOnly() {
        AcademicRecord record = new AcademicRecord();
        record.setCourses(List.of(new RecordCourse("CSCI 104L", CourseStatus.COMPLETED)));

        assertThatThrownBy(() -> record.setCourses(List.of(
                new RecordCourse("CSCI 201", CourseStatus.INPROGRESS),
                new RecordCourse("CSCI 201", CourseStatus.COMPLETED))))
                .isInstanceOf(IllegalArgumentException.class);
        // A rejected change leaves the old courses in place.
        assertThat(record.getCompletedCourseIds()).containsExactly("CSCI 104L");

        assertThatThrownBy(() -> record.getCourses().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> record.getRequired().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void academicRecordOwnerCantChange() {
        AcademicRecord record = new AcademicRecord(user);
        record.setUserId(user);  // same owner is fine
        assertThatThrownBy(() -> record.setUserId(UUID.randomUUID())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void recordCourseNeedsIdAndStatus() {
        assertThatThrownBy(() -> new RecordCourse(" ", CourseStatus.COMPLETED)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RecordCourse("CSCI 201", null)).isInstanceOf(NullPointerException.class);
    }
}
