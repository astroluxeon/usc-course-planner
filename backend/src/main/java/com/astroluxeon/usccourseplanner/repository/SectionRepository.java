package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Section;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SectionRepository extends JpaRepository<Section, Integer> {

    long countByTermAndYear(Term term, int year);
    // Provides database access for course sections.
    // findById(29930) looks up a section by its USC section number.

    List<Section> findByCourse_CodeAndTermAndYear(String courseCode, Term term, int year);

    List<Section> findByTermAndYear(Term term, int year);
}
