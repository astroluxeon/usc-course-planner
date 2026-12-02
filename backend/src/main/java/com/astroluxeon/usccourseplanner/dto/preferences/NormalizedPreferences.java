package com.astroluxeon.usccourseplanner.dto.preferences;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * Preferences after validation: lists are never null, sorted and de-duplicated, overlapping
 * unavailable times are merged, and course ids look like "CSCI 201". Unit limits are either
 * both null (no preference) or both set.
 */
public record NormalizedPreferences(
        Double minUnits,
        Double maxUnits,
        List<DayOfWeek> daysOff,
        List<TimeRangeDto> unavailableTimes,
        LocalTime preferredStartTime,
        LocalTime preferredEndTime,
        List<String> preferredCourses,
        List<String> excludedCourses) {

    public static final NormalizedPreferences NONE =
            new NormalizedPreferences(null, null, List.of(), List.of(), null, null, List.of(), List.of());

    public NormalizedPreferences {
        daysOff = List.copyOf(daysOff);
        unavailableTimes = List.copyOf(unavailableTimes);
        preferredCourses = List.copyOf(preferredCourses);
        excludedCourses = List.copyOf(excludedCourses);
    }
}
