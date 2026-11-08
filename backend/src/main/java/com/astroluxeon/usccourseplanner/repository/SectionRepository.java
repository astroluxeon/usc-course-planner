package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Section;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SectionRepository extends JpaRepository<Section, Integer> {
    // Provides database access for course sections.
}
