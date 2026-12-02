package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import jakarta.persistence.*;

import java.util.Objects;
import java.math.BigDecimal;

/**
 * A student's status for a catalog course, independent of the shared Course object.
 *
 * courseId is a plain string, not a link to Course: STARS lists transfer and older
 * courses that may not be in our catalog. Look it up with courseRepository.findById(...)
 * when you need catalog info. Stored in record_courses (column course_code).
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
    private CourseStatus courseStatus;

    @Column(length = 200)
    private String title;

    @Column(precision = 6, scale = 2)
    private BigDecimal units;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Term term;

    @Column(name = "term_year")
    private Integer termYear;

    protected RecordCourse() {
    }

    public RecordCourse(String courseId, CourseStatus courseStatus) {
        if (courseId == null || courseId.isBlank()) {
            throw new IllegalArgumentException("courseId must not be blank");
        }
        this.id = new RecordCourseId(null, courseId);
        this.courseStatus = Objects.requireNonNull(courseStatus, "courseStatus");
    }

    public String getCourseId() {
        return id.getCourseId();
    }

    public CourseStatus getCourseStatus() {
        return courseStatus;
    }

    public AcademicRecord getRecord() {
        return record;
    }

    public RecordCourseId getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public BigDecimal getUnits() {
        return units;
    }

    public void setUnits(BigDecimal units) {
        this.units = units;
    }

    public void setUnits(int units) {
        setUnits(BigDecimal.valueOf(units));
    }

    public Term getTerm() {
        return term;
    }

    public Integer getTermYear() {
        return termYear;
    }

    /** Term the course was (or is being) taken, e.g. FALL 2025. Either may be null. */
    public void setTaken(Term term, Integer termYear) {
        this.term = term;
        this.termYear = termYear;
    }

    /** Called by AcademicRecord.setCourses. */
    void attachTo(AcademicRecord owner) {
        this.record = owner;
        this.id = new RecordCourseId(owner.getId(), id.getCourseId());
    }

    /** Called by AcademicRecord.setCourses when the same course is already saved. */
    void copyFrom(RecordCourse other) {
        this.courseStatus = other.courseStatus;
        this.title = other.title;
        this.units = other.units;
        this.term = other.term;
        this.termYear = other.termYear;
    }
}
