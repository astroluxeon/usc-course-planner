package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CourseRepository extends JpaRepository<Course, String> {

    // Existing methods used by teammates.
    List<Course> findByTags_Name(String tagName);

    List<Course> findByDepartment(String department);

    @EntityGraph(attributePaths = "sections")
    @Query("""
        SELECT DISTINCT c
        FROM Course c
        WHERE (
            :query IS NULL
            OR LOCATE(:query, LOWER(c.code)) > 0
            OR LOCATE(:query, LOWER(c.title)) > 0
            OR LOCATE(:query, LOWER(c.description)) > 0
        )
        AND (
            :department IS NULL
            OR LOWER(c.department) = :department
        )
        AND (
            :term IS NULL
            OR EXISTS (
                SELECT s.id
                FROM Section s
                WHERE s.course = c
                  AND s.term = :term
            )
        )
        ORDER BY c.code
        """)
    List<Course> search(
        @Param("query") String query,
        @Param("department") String department,
        @Param("term") Term term
    );
}