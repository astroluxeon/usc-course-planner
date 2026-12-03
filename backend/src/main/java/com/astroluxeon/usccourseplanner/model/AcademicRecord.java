package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Student progress and unmet requirements populated by the STARS parser.
 *
 * Works as a plain object (Person 5's AcademicProgressService / PrerequisiteService)
 * and as a database entity: one row in academic_records per user. To save it, set the
 * owner with setUserId(...) and call academicRecordRepository.save(record).
 *
 * getCourses() and getRequired() are read-only; replace them with setCourses / setRequired.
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

    /** Parsed upload, including attempts and requirement wording the planner cannot model. No PDF or USC ID. */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "stars_report", columnDefinition = "LONGTEXT")
    private String starsReport;

    @OneToMany(mappedBy = "record", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RecordCourse> courses = new ArrayList<>();

    @OneToMany(mappedBy = "record", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Requirement> requirements = new ArrayList<>();

    public AcademicRecord() {
    }

    public AcademicRecord(UUID userId) {
        setUserId(userId);
    }

    public AcademicRecord(String major, String minor, Collection<RecordCourse> courses,
                          Collection<Requirement> required) {
        this.major = major;
        this.minor = minor;
        setCourses(courses);
        setRequired(required);
    }

    public Long getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    /** The account that owns this record. Required before saving; can't be changed afterwards. */
    public void setUserId(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        if (this.userId != null && !this.userId.equals(userId)) {
            throw new IllegalStateException("This academic record already belongs to another user");
        }
        this.userId = userId;
    }

    public String getMajor() {
        return major;
    }

    public void setMajor(String major) {
        this.major = major;
    }

    public String getMinor() {
        return minor;
    }

    public void setMinor(String minor) {
        this.minor = minor;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public String getStarsReport() {
        return starsReport;
    }

    public void setStarsReport(String starsReport) {
        this.starsReport = starsReport;
    }

    /** Read-only view. */
    public List<RecordCourse> getCourses() {
        return Collections.unmodifiableList(courses);
    }

    /**
     * The parser supplies one effective status per canonical catalog course ID.
     * Replaces every course. A course that was already saved keeps its row and gets the
     * new status, so re-uploading STARS doesn't delete and re-insert the same key.
     */
    public void setCourses(Collection<RecordCourse> newCourses) {
        List<RecordCourse> snapshot = List.copyOf(Objects.requireNonNull(newCourses, "courses"));
        Set<String> ids = new HashSet<>();
        for (RecordCourse course : snapshot) {
            if (!ids.add(CourseIdentifiers.key(course.getCourseId()))) {
                throw new IllegalArgumentException("Duplicate record course: " + course.getCourseId());
            }
        }
        Map<String, RecordCourse> existing = new HashMap<>();
        for (RecordCourse course : courses) {
            existing.put(CourseIdentifiers.key(course.getCourseId()), course);
        }
        courses.clear();
        for (RecordCourse course : snapshot) {
            RecordCourse saved = existing.get(CourseIdentifiers.key(course.getCourseId()));
            if (saved != null && saved != course) {
                saved.copyFrom(course);
                courses.add(saved);
            } else {
                course.attachTo(this);
                courses.add(course);
            }
        }
    }

    /** Read-only view, in the order the parser supplied them. */
    public List<Requirement> getRequired() {
        return Collections.unmodifiableList(requirements);
    }

    public void setRequired(Collection<Requirement> required) {
        List<Requirement> snapshot = List.copyOf(Objects.requireNonNull(required, "required"));
        requirements.clear();
        for (Requirement requirement : snapshot) {
            requirement.setRecord(this);
            requirements.add(requirement);
        }
    }

    public Set<String> getCompletedCourseIds() {
        return courseIdsWithStatus(CourseStatus.COMPLETED);
    }

    public Set<String> getInProgressCourseIds() {
        return courseIdsWithStatus(CourseStatus.INPROGRESS);
    }

    public Set<String> getTransferredCourseIds() {
        return courseIdsWithStatus(CourseStatus.TRANSFERRED);
    }

    public Optional<RecordCourse> findCourse(String courseId) {
        String key = CourseIdentifiers.key(courseId);
        return courses.stream().filter(c -> CourseIdentifiers.key(c.getCourseId()).equals(key)).findFirst();
    }

    /** True for COMPLETED or TRANSFERRED courses; in-progress courses don't count yet. */
    public boolean hasCompleted(String courseId) {
        return findCourse(courseId).map(c -> c.getCourseStatus() != CourseStatus.INPROGRESS).orElse(false);
    }

    private Set<String> courseIdsWithStatus(CourseStatus status) {
        return courses.stream()
                .filter(course -> course.getCourseStatus() == status)
                .map(RecordCourse::getCourseId)
                .collect(Collectors.toUnmodifiableSet());
    }
}
