package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Plan;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlanRepository extends JpaRepository<Plan, Long> {
    // Provides database access for saved course plans.
    // Always scope lookups to the logged-in user so students only see their own plans.

    List<Plan> findByUserIdOrderByUpdatedAtDesc(UUID userId);

    List<Plan> findByUserIdAndTermAndYear(UUID userId, Term term, int year);

    /** Empty if the plan doesn't exist OR belongs to someone else. */
    Optional<Plan> findByIdAndUserId(Long id, UUID userId);
}
