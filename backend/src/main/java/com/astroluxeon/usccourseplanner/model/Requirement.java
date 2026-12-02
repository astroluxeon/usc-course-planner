package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.math.BigDecimal;

/**
 * An unmet STARS requirement: choose coursesNeeded distinct courses from courseOptions.
 *
 * Eligible courses are courseOptions, plus every course with the given tag if tag is set
 * (e.g. tag GE-A means "any GE-A course"). Stored in requirements + requirement_options.
 */
@Entity
@Table(name = "requirements")
public class Requirement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "record_id")
    private AcademicRecord record;

    @Enumerated(EnumType.STRING)
    @Column(name = "requirement_type", nullable = false, length = 10)
    private RequirementType requirementType;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(name = "courses_needed", nullable = false)
    private int coursesNeeded;

    /** Optional additional unit minimum; coursesNeeded still requires at least one distinct course. */
    @Column(name = "units_needed", precision = 6, scale = 2)
    private BigDecimal unitsNeeded;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tag_id")
    private Tag tag;

    /** Course IDs such as "CSCI 270". Not linked to Course, for the same reason as RecordCourse. */
    @ElementCollection
    @CollectionTable(name = "requirement_options", joinColumns = @JoinColumn(name = "requirement_id"))
    @Column(name = "course_code", nullable = false, length = 20)
    private List<String> courseOptions = new ArrayList<>();

    protected Requirement() {
    }

    public Requirement(RequirementType requirementType, String description, int coursesNeeded,
                       Collection<String> courseOptions) {
        this.requirementType = Objects.requireNonNull(requirementType, "requirementType");
        this.description = Objects.requireNonNull(description, "description");
        if (coursesNeeded < 1) {
            throw new IllegalArgumentException("An unmet requirement must need at least one course");
        }
        Objects.requireNonNull(courseOptions, "courseOptions");
        if (courseOptions.stream().anyMatch(id -> id == null || id.isBlank())) {
            throw new IllegalArgumentException("courseOptions must contain nonblank course IDs");
        }
        this.coursesNeeded = coursesNeeded;
        this.courseOptions = new ArrayList<>(new LinkedHashSet<>(courseOptions));
    }

    public Long getId() {
        return id;
    }

    public AcademicRecord getRecord() {
        return record;
    }

    void setRecord(AcademicRecord record) {
        this.record = record;
    }

    public RequirementType getRequirementType() {
        return requirementType;
    }

    public String getDescription() {
        return description;
    }

    /** Number still needed when STARS was parsed, rather than the original total. */
    public int getCoursesNeeded() {
        return coursesNeeded;
    }

    public BigDecimal getUnitsNeeded() {
        return unitsNeeded;
    }

    public void setUnitsNeeded(BigDecimal unitsNeeded) {
        if (unitsNeeded != null && unitsNeeded.signum() <= 0) {
            throw new IllegalArgumentException("unitsNeeded must be positive");
        }
        this.unitsNeeded = unitsNeeded;
    }

    /** Alternatives within one requirement (read-only); separate Requirement objects are separate obligations. */
    public List<String> getCourseOptions() {
        return Collections.unmodifiableList(courseOptions);
    }

    /** Optional: "any course with this tag" also satisfies the requirement. */
    public Tag getTag() {
        return tag;
    }

    public void setTag(Tag tag) {
        this.tag = tag;
    }
}
