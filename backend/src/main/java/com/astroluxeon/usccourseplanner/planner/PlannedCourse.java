package com.astroluxeon.usccourseplanner.planner;

import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import java.util.List;

/** requirementId is null for added prerequisites and wanted extras. */
public record PlannedCourse(
        String courseId,
        String name,
        double units,
        String requirementId,
        String requirementName,
        RequirementType requirementType,
        boolean addedAsPrerequisite,
        List<String> sectionIds,
        List<String> alternativeCourseIds) {
}
