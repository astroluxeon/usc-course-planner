package com.astroluxeon.usccourseplanner.repository;

import com.astroluxeon.usccourseplanner.model.Plan;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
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

    /** Internal catalog maintenance; normal API lookups remain scoped to the account. */
    @EntityGraph(attributePaths = "sections")
    @Query("select distinct p from Plan p join p.sections s where s.id in :sectionIds")
    List<Plan> findAffectedBySectionIds(@Param("sectionIds") Collection<Integer> sectionIds);
}
