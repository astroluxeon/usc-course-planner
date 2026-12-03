package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import com.astroluxeon.usccourseplanner.model.CourseIdentifiers;
import com.astroluxeon.usccourseplanner.model.RecordCourse;
import com.astroluxeon.usccourseplanner.model.Requirement;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Makes the unmet requirements from STARS available to future plan generation. */
@Service
public class AcademicProgressService {
    private final PrerequisiteService prerequisiteService;

    public AcademicProgressService(PrerequisiteService prerequisiteService) {
        this.prerequisiteService = Objects.requireNonNull(prerequisiteService, "prerequisiteService");
    }

    /**
     * Potential courses across all unmet requirements, excluding recorded courses.
     * Does not subtract completed courses from coursesNeeded: STARS already did that.
     */
    public Set<String> getRemainingRequiredCourseIds(AcademicRecord record) {
        Objects.requireNonNull(record, "record");
        Set<String> candidates = new LinkedHashSet<>();
        for (Requirement requirement : record.getRequired()) {
            candidates.addAll(requirement.getCourseOptions());
        }
        for (RecordCourse course : record.getCourses()) {
            candidates.removeIf(id -> CourseIdentifiers.key(id).equals(CourseIdentifiers.key(course.getCourseId())));
        }
        return Set.copyOf(candidates);
    }

    /** Assumes current in-progress courses will pass when planning required courses for a later term. */
    public Set<String> getEligibleRequiredCourseIds(AcademicRecord record,
            Map<String, ? extends Collection<String>> prerequisitesByCourseId) {
        return getEligibleRequiredCourseIds(record, prerequisitesByCourseId, true);
    }

    /**
     * Filters requirement options to courses with known catalog prerequisites that are satisfied.
     * Returns candidates, not a plan; the planner must still honor each requirement's coursesNeeded.
     */
    public Set<String> getEligibleRequiredCourseIds(AcademicRecord record,
            Map<String, ? extends Collection<String>> prerequisitesByCourseId,
            boolean assumeInProgressCompleted) {
        Set<String> candidates = new LinkedHashSet<>(getRemainingRequiredCourseIds(record));
        Set<String> eligible = prerequisiteService.getEligibleCourseIds(record, prerequisitesByCourseId, assumeInProgressCompleted)
                .stream().map(CourseIdentifiers::key).collect(java.util.stream.Collectors.toSet());
        candidates.removeIf(id -> !eligible.contains(CourseIdentifiers.key(id)));
        return Set.copyOf(candidates);
    }
}
