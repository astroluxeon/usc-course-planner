package com.astroluxeon.usccourseplanner.planner;

import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import java.util.List;

/** Remaining distinct course count and optional unit minimum, already net of STARS credit. */
public record OpenRequirement(
        String requirementId,
        String name,
        RequirementType type,
        List<String> optionCourseIds,
        int coursesNeeded,
        Double unitsNeeded) {

    public OpenRequirement(String requirementId, String name, RequirementType type,
                           List<String> optionCourseIds, int coursesNeeded) {
        this(requirementId, name, type, optionCourseIds, coursesNeeded, null);
    }

    public OpenRequirement {
        optionCourseIds = optionCourseIds == null ? List.of() : List.copyOf(optionCourseIds);
        if (coursesNeeded < 0) {
            throw new IllegalArgumentException("coursesNeeded cannot be negative for " + requirementId);
        }
        if (unitsNeeded != null && (!Double.isFinite(unitsNeeded) || unitsNeeded <= 0)) {
            throw new IllegalArgumentException("unitsNeeded must be positive for " + requirementId);
        }
    }
}
