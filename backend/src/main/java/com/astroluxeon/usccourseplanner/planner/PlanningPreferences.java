package com.astroluxeon.usccourseplanner.planner;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;

/** Unit defaults and limits come from the detailed design. */
public record PlanningPreferences(
        Double minUnits,
        Double maxUnits,
        Set<DayOfWeek> noClassesOn,
        LocalTime preferredStart,
        LocalTime preferredEnd,
        Set<String> wantedCourseIds,
        Set<String> excludedCourseIds,
        Set<MeetingSlot> unavailableTimes) {

    public static final double DEFAULT_MIN_UNITS = 12;
    public static final double DEFAULT_MAX_UNITS = 18;
    public static final double MIN_UNITS_FLOOR = 8;
    public static final double MAX_UNITS_CAP = 22;

    public PlanningPreferences {
        noClassesOn = noClassesOn == null ? Set.of() : Set.copyOf(noClassesOn);
        wantedCourseIds = wantedCourseIds == null ? Set.of() : Set.copyOf(wantedCourseIds);
        excludedCourseIds = excludedCourseIds == null ? Set.of() : Set.copyOf(excludedCourseIds);
        unavailableTimes = unavailableTimes == null ? Set.of() : Set.copyOf(unavailableTimes);
        double min = minUnits == null ? DEFAULT_MIN_UNITS : Math.max(MIN_UNITS_FLOOR, minUnits);
        double max = maxUnits == null ? DEFAULT_MAX_UNITS : Math.min(MAX_UNITS_CAP, maxUnits);
        if (min > max) {
            throw new IllegalArgumentException("Minimum units (" + min + ") exceed maximum units (" + max + ")");
        }
        if (preferredStart != null && preferredEnd != null && !preferredStart.isBefore(preferredEnd)) {
            throw new IllegalArgumentException("Preferred start time must be before preferred end time");
        }
    }

    public static PlanningPreferences defaults() {
        return new PlanningPreferences(null, null, null, null, null, null, null, null);
    }

    public double effectiveMinUnits() {
        return minUnits == null ? DEFAULT_MIN_UNITS : Math.max(MIN_UNITS_FLOOR, minUnits);
    }

    public double effectiveMaxUnits() {
        return maxUnits == null ? DEFAULT_MAX_UNITS : Math.min(MAX_UNITS_CAP, maxUnits);
    }
}
