package com.astroluxeon.usccourseplanner.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

/** Identifies a course within a particular academic record: (record_id, course_code). */
@Embeddable
public class RecordCourseId implements Serializable {

    @Column(name = "record_id")
    private Long recordId;

    @Column(name = "course_code", length = 20)
    private String courseId;

    protected RecordCourseId() {
    }

    public RecordCourseId(Long recordId, String courseId) {
        this.recordId = recordId;
        this.courseId = courseId;
    }

    public Long getRecordId() {
        return recordId;
    }

    public String getCourseId() {
        return courseId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof RecordCourseId other)) return false;
        return Objects.equals(recordId, other.recordId) && Objects.equals(courseId, other.courseId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(recordId, courseId);
    }
}
