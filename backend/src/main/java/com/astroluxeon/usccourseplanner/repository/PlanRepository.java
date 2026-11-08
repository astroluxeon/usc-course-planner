package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Plan;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanRepository extends JpaRepository<Plan, Long> {
    // Provides database access for saved course plans.
}
