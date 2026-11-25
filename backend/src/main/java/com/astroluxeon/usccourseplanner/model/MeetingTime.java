package com.astroluxeon.usccourseplanner.model;

import jakarta.persistence.*;

import java.time.DayOfWeek;
import java.time.LocalTime;

/**
 * Represents one weekly meeting of a section: one day, one time block.
 * A Mon/Wed lecture is stored as two rows, so conflict checks stay simple.
 */
@Entity
@Table(name = "meeting_times")
public class MeetingTime {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "section_id")
    private Section section;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false, length = 10)
    private DayOfWeek dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(length = 60)
    private String location;

    protected MeetingTime() {}

    public MeetingTime(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime, String location) {
        this.dayOfWeek = dayOfWeek;
        this.startTime = startTime;
        this.endTime = endTime;
        this.location = location;
    }

    /** Same day and overlapping times. Back-to-back (11:50 end, 11:50 start) is not a conflict. */
    public boolean overlaps(MeetingTime other) {
        return dayOfWeek == other.dayOfWeek
                && startTime.isBefore(other.endTime)
                && other.startTime.isBefore(endTime);
    }

    public Long getId() { return id; }
    public Section getSection() { return section; }
    void setSection(Section section) { this.section = section; }
    public DayOfWeek getDayOfWeek() { return dayOfWeek; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public String getLocation() { return location; }
}
