package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Course;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRepository extends JpaRepository<Course, String> {
    // Provides database access for course catalog entries.
}
