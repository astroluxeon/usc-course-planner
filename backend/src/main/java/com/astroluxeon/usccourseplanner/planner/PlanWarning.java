package com.astroluxeon.usccourseplanner.planner;

public record PlanWarning(Kind kind, String courseId, String requirementId, String message) {

    public enum Kind {
        UNKNOWN_COURSE,
        REQUIREMENT_UNSATISFIABLE,
        PREREQUISITE_NOT_IN_CATALOG,
        PREREQUISITE_CYCLE,
        BELOW_MIN_UNITS,
        NOT_SCHEDULED,
        PREFERENCES_RELAXED,
        SECTION_DATA_UNAVAILABLE,
        NO_CONFLICT_FREE_SECTIONS
    }
}
