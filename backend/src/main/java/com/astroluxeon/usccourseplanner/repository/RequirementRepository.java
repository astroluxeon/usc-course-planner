package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Requirement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RequirementRepository extends JpaRepository<Requirement, Long> {
    // Provides database access for academic requirements.

    List<Requirement> findByRecord_UserId(UUID userId);
}
