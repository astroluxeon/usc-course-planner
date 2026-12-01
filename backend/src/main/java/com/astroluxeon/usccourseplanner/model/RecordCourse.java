package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;

import java.util.Objects;

/** A student's status for a catalog course, independent of the shared Course object. */
public final class RecordCourse {
    private final String courseId;
    private final CourseStatus courseStatus;

    public RecordCourse(String courseId, CourseStatus courseStatus) {
        if (courseId == null || courseId.isBlank()) {
            throw new IllegalArgumentException("courseId must not be blank");
        }
        this.courseId = courseId;
        this.courseStatus = Objects.requireNonNull(courseStatus, "courseStatus");
    }

    public String getCourseId() {
        return courseId;
    }

    public CourseStatus getCourseStatus() {
        return courseStatus;
    }
}
