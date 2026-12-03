package com.astroluxeon.usccourseplanner.dto.plan;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * One problem found in a plan. days/start/end give the clashing time where there is one, so the
 * calendar can highlight it. courseIds and sectionIds list everything involved.
 */
public record PlanIssue(
        Severity severity,
        Kind kind,
        List<String> courseIds,
        List<String> sectionIds,
        List<DayOfWeek> days,
        @JsonFormat(pattern = "HH:mm") LocalTime start,
        @JsonFormat(pattern = "HH:mm") LocalTime end,
        String message) {

    /** ERROR: the student can't actually attend this plan. WARNING: it goes against a preference. */
    public enum Severity {
        ERROR,
        WARNING
    }

    public enum Kind {
        /** Two chosen sections meet at the same time. */
        TIME_CONFLICT(Severity.ERROR),
        /** The same course appears twice. */
        DUPLICATE_COURSE(Severity.ERROR),
        MISSING_SECTION_COMPONENT(Severity.ERROR),
        INVALID_SECTION_SELECTION(Severity.ERROR),
        MISSING_PREREQUISITE(Severity.ERROR),
        ALREADY_RECORDED(Severity.WARNING),
        ACADEMIC_RECORD_MISSING(Severity.WARNING),
        /** A section meets during one of the student's unavailable times. */
        UNAVAILABLE_TIME(Severity.ERROR),
        /** A section meets on a day the student asked to keep free. */
        DAY_OFF(Severity.WARNING),
        /** A section starts before or ends after the preferred time window. */
        OUTSIDE_PREFERRED_HOURS(Severity.WARNING),
        /** The plan includes a course the student excluded. */
        EXCLUDED_COURSE(Severity.WARNING),
        BELOW_MIN_UNITS(Severity.WARNING),
        ABOVE_MAX_UNITS(Severity.WARNING);

        private final Severity severity;

        Kind(Severity severity) {
            this.severity = severity;
        }

        public Severity severity() {
            return severity;
        }
    }
}
