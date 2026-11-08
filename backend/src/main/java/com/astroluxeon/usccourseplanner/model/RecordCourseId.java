package com.astroluxeon.usccourseplanner.model;

import java.io.Serializable;

public record RecordCourseId(Long recordId, String courseId) implements Serializable {
    // Identifies a course within a particular academic record.
}
