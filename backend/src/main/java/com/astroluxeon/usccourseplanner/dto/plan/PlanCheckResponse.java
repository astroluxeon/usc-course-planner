package com.astroluxeon.usccourseplanner.dto.plan;

import java.util.List;

/**
 * Result of checking one term. valid is false when there is at least one ERROR issue.
 * minUnits/maxUnits are the limits that were applied (the student's or the 12-18 default).
 * Issues are sorted: errors first.
 *
 * <p>courses echoes the plan with everything filled in from the catalog (names, units, section
 * types and meeting times), so the plan view can draw a plan it only had ids for.
 */
public record PlanCheckResponse(
        boolean valid,
        double totalUnits,
        double minUnits,
        double maxUnits,
        List<PlanIssue> issues,
        List<PlanCheckRequest.Course> courses) {
}
