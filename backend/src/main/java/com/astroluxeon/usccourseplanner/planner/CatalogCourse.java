package com.astroluxeon.usccourseplanner.planner;

import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import java.util.List;
import java.util.Set;

/** Prerequisites are all required (AND). Empty offeredTerms = every term. */
public record CatalogCourse(
        String courseId,
        String name,
        double units,
        List<String> prerequisiteCourseIds,
        Set<Term> offeredTerms,
        Set<RequirementType> requirementTypes,
        List<CourseSection> sections) {

    public CatalogCourse {
        if (courseId == null || courseId.isBlank()) {
            throw new IllegalArgumentException("courseId is required");
        }
        if (units < 0) {
            throw new IllegalArgumentException("units cannot be negative for " + courseId);
        }
        prerequisiteCourseIds = prerequisiteCourseIds == null ? List.of() : List.copyOf(prerequisiteCourseIds);
        offeredTerms = offeredTerms == null ? Set.of() : Set.copyOf(offeredTerms);
        requirementTypes = requirementTypes == null ? Set.of() : Set.copyOf(requirementTypes);
        sections = sections == null ? List.of() : List.copyOf(sections);
    }

    public boolean offeredIn(Term term) {
        return offeredTerms.isEmpty() || offeredTerms.contains(term);
    }
}
