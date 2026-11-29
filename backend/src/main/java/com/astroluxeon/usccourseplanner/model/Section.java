package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a specific course offering with an instructor and meeting times,
 * e.g. CSCI 201 lecture 29930 in Spring 2027.
 *
 * The ID is the USC section number (SectionRepository uses Integer IDs).
 * A section belongs to a course rather than extending Course, so course info
 * (title, units, prereqs) is stored once and shared by all its sections.
 */
@Entity
@Table(name = "sections")
public class Section {

    /** USC section number, e.g. 29930. */
    @Id
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_code")
    private Course course;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Term term;

    /** Column named term_year because YEAR is a reserved word in some databases. */
    @Column(name = "term_year", nullable = false)
    private int year;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private SectionType type;

    @Column(length = 120)
    private String instructor;

    private Integer capacity;

    @OneToMany(mappedBy = "section", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MeetingTime> meetingTimes = new ArrayList<>();

    protected Section() {}

    public Section(Integer id) {
        this.id = id;
    }

    public void addMeetingTime(MeetingTime meetingTime) {
        meetingTimes.add(meetingTime);
        meetingTime.setSection(this);
    }

    /** Removes all meeting times; the old rows are deleted (orphanRemoval). */
    public void clearMeetingTimes() {
        meetingTimes.clear();
    }

    /** True if any meeting of this section overlaps any meeting of the other. */
    public boolean conflictsWith(Section other) {
        for (MeetingTime a : meetingTimes) {
            for (MeetingTime b : other.meetingTimes) {
                if (a.overlaps(b)) return true;
            }
        }
        return false;
    }

    public Integer getId() { return id; }
    public Course getCourse() { return course; }
    void setCourse(Course course) { this.course = course; }
    public Term getTerm() { return term; }
    public void setTerm(Term term) { this.term = term; }
    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }
    public SectionType getType() { return type; }
    public void setType(SectionType type) { this.type = type; }
    public String getInstructor() { return instructor; }
    public void setInstructor(String instructor) { this.instructor = instructor; }
    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer capacity) { this.capacity = capacity; }
    public List<MeetingTime> getMeetingTimes() { return meetingTimes; }
}
