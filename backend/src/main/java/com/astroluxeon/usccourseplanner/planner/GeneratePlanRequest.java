package com.astroluxeon.usccourseplanner.planner;

/** input is optional; null means load the user's own data. */
public record GeneratePlanRequest(Integer startTerm, Integer numTerms, PlanningInput input) {
}
