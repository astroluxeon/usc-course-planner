package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Course;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CourseRepository extends JpaRepository<Course, String> {
    // Provides database access for course catalog entries.
    // findById("CSCI 201") looks up a course by its code.

    List<Course> findByTags_Name(String tagName);

    List<Course> findByDepartment(String department);

    /**
     * Courses whose code begins with this, e.g. "PHYS 152" finds "PHYS 152L".
     *
     * STARS prints a course's suffix letters in its own column and does not always
     * print all of them, so a STARS row can be one or two letters short of the
     * catalog's code ("MUSC 200" with GE flags against the catalog's MUSC 200mgw).
     * Matching on the department and number lets the title still be found.
     */
    List<Course> findByCodeStartingWith(String codePrefix);
}
