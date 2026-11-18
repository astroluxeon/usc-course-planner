package com.astroluxeon.usccourseplanner.planner;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Collections;
import java.util.Set;

/** Null start/end means TBA, which never conflicts. */
public record MeetingSlot(Set<DayOfWeek> days, LocalTime start, LocalTime end) {

    public MeetingSlot {
        days = days == null ? Set.of() : Set.copyOf(days);
        if (start != null && end != null && !start.isBefore(end)) {
            throw new IllegalArgumentException("Meeting start must be before end: " + start + "-" + end);
        }
    }

    public boolean isTba() {
        return start == null || end == null || days.isEmpty();
    }

    public boolean overlaps(MeetingSlot other) {
        if (isTba() || other.isTba() || Collections.disjoint(days, other.days)) {
            return false;
        }
        return start.isBefore(other.end) && other.start.isBefore(end);
    }
}
