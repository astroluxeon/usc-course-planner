package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Course;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CourseRepository extends JpaRepository<Course, String> {
    // Provides database access for course catalog entries.
    // findById("CSCI 201") looks up a course by its code.

    List<Course> findByTags_Name(String tagName);

    List<Course> findByDepartment(String department);
}
