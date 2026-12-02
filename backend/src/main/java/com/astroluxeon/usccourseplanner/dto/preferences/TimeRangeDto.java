package com.astroluxeon.usccourseplanner.dto.preferences;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.DayOfWeek;
import java.time.LocalTime;

/** One weekly unavailable block. Times are "HH:mm" (24-hour), the format of an HTML time input. */
public record TimeRangeDto(
        DayOfWeek day,
        @JsonFormat(pattern = "HH:mm") LocalTime start,
        @JsonFormat(pattern = "HH:mm") LocalTime end) {
}
