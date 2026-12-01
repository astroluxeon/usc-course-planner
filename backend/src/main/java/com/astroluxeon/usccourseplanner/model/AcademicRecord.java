package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Represents a student's major, minor, the courses on their STARS report, and
 * their remaining requirements. One record per user (user_id is unique).
 *
 * On a new STARS upload, call clearParsedData() and add the new courses and
 * requirements; orphanRemoval deletes the old rows in the same transaction.
 */
@Entity
@Table(name = "academic_records")
public class AcademicRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", length = 36, nullable = false, unique = true, updatable = false)
    private UUID userId;

    @Column(length = 128)
    private String major;

    @Column(length = 128)
    private String minor;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "record", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RecordCourse> courses = new ArrayList<>();

    @OneToMany(mappedBy = "record", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Requirement> requirements = new ArrayList<>();

    protected AcademicRecord() {}

    public AcademicRecord(UUID userId) {
        if (userId == null) throw new IllegalArgumentException("userId is required");
        this.userId = userId;
    }

    /** Adds a course from the STARS report. The code is stored as given, e.g. "CSCI 201". */
    public RecordCourse addCourse(String courseCode, CourseStatus status) {
        RecordCourse course = new RecordCourse(this, courseCode, status);
        courses.add(course);
        return course;
    }

    public Requirement addRequirement(Requirement requirement) {
        requirements.add(requirement);
        requirement.setRecord(this);
        return requirement;
    }

    /** Removes all courses and requirements, e.g. before saving a newly parsed STARS report. */
    public void clearParsedData() {
        courses.clear();
        requirements.clear();
    }

    public Optional<RecordCourse> findCourse(String courseCode) {
        return courses.stream().filter(c -> c.getCourseCode().equals(courseCode)).findFirst();
    }

    /** True only for COMPLETED or TRANSFERRED courses; in-progress courses don't count yet. */
    public boolean hasCompleted(String courseCode) {
        return findCourse(courseCode).map(c -> c.getStatus() != CourseStatus.INPROGRESS).orElse(false);
    }

    public Long getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getMajor() { return major; }
    public void setMajor(String major) { this.major = major; }
    public String getMinor() { return minor; }
    public void setMinor(String minor) { this.minor = minor; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public List<RecordCourse> getCourses() { return courses; }
    public List<Requirement> getRequirements() { return requirements; }
}
