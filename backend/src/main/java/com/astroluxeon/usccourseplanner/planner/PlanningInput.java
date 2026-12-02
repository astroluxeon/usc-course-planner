package com.astroluxeon.usccourseplanner.planner;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record PlanningInput(
        Set<String> completedCourseIds,
        Set<String> inProgressCourseIds,
        List<OpenRequirement> requirements,
        Map<String, CatalogCourse> catalog,
        PlanningPreferences preferences) {

    public PlanningInput {
        completedCourseIds = completedCourseIds == null ? Set.of() : Set.copyOf(completedCourseIds);
        inProgressCourseIds = inProgressCourseIds == null ? Set.of() : Set.copyOf(inProgressCourseIds);
        requirements = requirements == null ? List.of() : List.copyOf(requirements);
        catalog = catalog == null ? Map.of() : Map.copyOf(catalog);
        preferences = preferences == null ? PlanningPreferences.defaults() : preferences;
    }
}
