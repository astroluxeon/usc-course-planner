package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;

import java.util.Objects;
import java.util.Set;

/** Explains prerequisite eligibility and whether the course is already on the student's record. */
public record CourseEligibility(String courseId, CourseStatus recordedStatus,
                                Set<String> missingPrerequisiteCourseIds) {
    public CourseEligibility {
        if (courseId == null || courseId.isBlank()) {
            throw new IllegalArgumentException("courseId must not be blank");
        }
        missingPrerequisiteCourseIds = Set.copyOf(
                Objects.requireNonNull(missingPrerequisiteCourseIds, "missingPrerequisiteCourseIds"));
    }

    public boolean isEligible() {
        return recordedStatus == null && missingPrerequisiteCourseIds.isEmpty();
    }
}
