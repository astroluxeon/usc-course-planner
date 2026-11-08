package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.RecordCourse;
import com.astroluxeon.usccourseplanner.model.RecordCourseId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecordCourseRepository extends JpaRepository<RecordCourse, RecordCourseId> {
    // Provides database access for courses linked to academic records.
}
