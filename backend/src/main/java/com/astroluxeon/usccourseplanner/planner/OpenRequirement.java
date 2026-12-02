package com.astroluxeon.usccourseplanner.planner;

import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import java.util.List;

/** coursesNeeded = how many more are still required. */
public record OpenRequirement(
        String requirementId,
        String name,
        RequirementType type,
        List<String> optionCourseIds,
        int coursesNeeded) {

    public OpenRequirement {
        optionCourseIds = optionCourseIds == null ? List.of() : List.copyOf(optionCourseIds);
        if (coursesNeeded < 0) {
            throw new IllegalArgumentException("coursesNeeded cannot be negative for " + requirementId);
        }
    }
}
