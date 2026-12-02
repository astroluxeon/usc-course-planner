package com.astroluxeon.usccourseplanner.dto.preferences;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * Body of PUT /api/preferences, which replaces all saved preferences. Every field is optional;
 * a missing list means "none". PreferencesNormalizer applies the defaults and limits.
 */
public record PreferencesRequest(
        Double minUnits,
        Double maxUnits,
        List<DayOfWeek> daysOff,
        List<TimeRangeDto> unavailableTimes,
        @JsonFormat(pattern = "HH:mm") LocalTime preferredStartTime,
        @JsonFormat(pattern = "HH:mm") LocalTime preferredEndTime,
        List<String> preferredCourses,
        List<String> excludedCourses) {
}
