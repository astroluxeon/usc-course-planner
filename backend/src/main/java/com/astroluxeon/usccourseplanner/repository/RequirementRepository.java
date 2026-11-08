package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Requirement;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequirementRepository extends JpaRepository<Requirement, Long> {
    // Provides database access for academic requirements.
}
