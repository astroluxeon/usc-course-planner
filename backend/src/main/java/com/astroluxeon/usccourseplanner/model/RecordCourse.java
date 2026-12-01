package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import jakarta.persistence.*;

/**
 * Links a course to a student's academic record and completion status.
 *
 * courseCode is a plain string, not a link to Course: STARS reports list
 * transfer and older courses that may not be in our catalog. Look the course
 * up with courseRepository.findById(courseCode) when you need catalog info.
 */
@Entity
@Table(name = "record_courses")
public class RecordCourse {

    @EmbeddedId
    private RecordCourseId id;

    @MapsId("recordId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "record_id")
    private AcademicRecord record;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private CourseStatus status;

    @Column(length = 200)
    private String title;

    private Integer units;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Term term;

    @Column(name = "term_year")
    private Integer termYear;

    protected RecordCourse() {}

    RecordCourse(AcademicRecord record, String courseCode, CourseStatus status) {
        if (courseCode == null || courseCode.isBlank()) throw new IllegalArgumentException("courseCode is required");
        if (status == null) throw new IllegalArgumentException("status is required");
        this.record = record;
        this.id = new RecordCourseId(record.getId(), courseCode);
        this.status = status;
    }

    public RecordCourseId getId() { return id; }
    public AcademicRecord getRecord() { return record; }
    public String getCourseCode() { return id.getCourseCode(); }
    public CourseStatus getStatus() { return status; }
    public void setStatus(CourseStatus status) { this.status = status; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Integer getUnits() { return units; }
    public void setUnits(Integer units) { this.units = units; }
    public Term getTerm() { return term; }
    public Integer getTermYear() { return termYear; }

    /** Term the course was (or is being) taken, e.g. FALL 2025. Either may be null. */
    public void setTaken(Term term, Integer termYear) {
        this.term = term;
        this.termYear = termYear;
    }
}
