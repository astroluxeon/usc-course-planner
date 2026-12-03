package com.astroluxeon.usccourseplanner.planner;

/** input is optional; null means load the user's own data. numTerms is a compatibility field: only null/1 are supported. */
public record GeneratePlanRequest(Integer startTerm, Integer numTerms, PlanningInput input) {
}
