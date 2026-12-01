package com.astroluxeon.usccourseplanner.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Objects;

/**
 * A block of time on one day when a student can't attend class,
 * e.g. TUESDAY 12:00-13:00. Stored in preference_unavailable_times.
 */
@Embeddable
public class UnavailableTime {

    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false, length = 10)
    private DayOfWeek dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    protected UnavailableTime() {}

    public UnavailableTime(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime) {
        if (dayOfWeek == null || startTime == null || endTime == null) {
            throw new IllegalArgumentException("day, start and end are required");
        }
        if (!endTime.isAfter(startTime)) {
            throw new IllegalArgumentException("end time must be after start time");
        }
        this.dayOfWeek = dayOfWeek;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    /** Same day and overlapping times. Back-to-back is not an overlap. */
    public boolean overlaps(MeetingTime meeting) {
        return dayOfWeek == meeting.getDayOfWeek()
                && startTime.isBefore(meeting.getEndTime())
                && meeting.getStartTime().isBefore(endTime);
    }

    public DayOfWeek getDayOfWeek() { return dayOfWeek; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof UnavailableTime other)) return false;
        return dayOfWeek == other.dayOfWeek
                && Objects.equals(startTime, other.startTime)
                && Objects.equals(endTime, other.endTime);
    }

    @Override
    public int hashCode() {
        return Objects.hash(dayOfWeek, startTime, endTime);
    }
}
