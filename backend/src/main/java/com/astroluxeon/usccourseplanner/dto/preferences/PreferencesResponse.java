package com.astroluxeon.usccourseplanner.dto.preferences;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;

/**
 * Saved preferences, in the same shape as PreferencesRequest so the frontend can send it back.
 * saved is false (and updatedAt null) when the student has never saved preferences.
 */
public record PreferencesResponse(
        Double minUnits,
        Double maxUnits,
        List<DayOfWeek> daysOff,
        List<TimeRangeDto> unavailableTimes,
        @JsonFormat(pattern = "HH:mm") LocalTime preferredStartTime,
        @JsonFormat(pattern = "HH:mm") LocalTime preferredEndTime,
        List<String> preferredCourses,
        List<String> excludedCourses,
        boolean saved,
        Instant updatedAt) {

    public static PreferencesResponse from(NormalizedPreferences p, Instant updatedAt) {
        return new PreferencesResponse(p.minUnits(), p.maxUnits(), p.daysOff(), p.unavailableTimes(),
                p.preferredStartTime(), p.preferredEndTime(), p.preferredCourses(), p.excludedCourses(),
                updatedAt != null, updatedAt);
    }
}
