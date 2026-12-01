package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import jakarta.persistence.*;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Represents a remaining academic requirement and its eligible course options,
 * e.g. "Choose 1: CSCI 270 or CSCI 310".
 *
 * Eligible courses are the explicit courseOptions, plus every course with the
 * given tag if tag is set (e.g. tag GE-A means "any GE-A course").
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
    private RequirementType type;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(name = "courses_needed", nullable = false)
    private int coursesNeeded = 1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tag_id")
    private Tag tag;

    /** Course codes such as "CSCI 270". Not linked to Course, for the same reason as RecordCourse. */
    @ElementCollection
    @CollectionTable(name = "requirement_options", joinColumns = @JoinColumn(name = "requirement_id"))
    @Column(name = "course_code", nullable = false, length = 20)
    private Set<String> courseOptions = new LinkedHashSet<>();

    protected Requirement() {}

    public Requirement(RequirementType type, String description, int coursesNeeded) {
        if (type == null) throw new IllegalArgumentException("type is required");
        if (description == null || description.isBlank()) throw new IllegalArgumentException("description is required");
        if (coursesNeeded < 1) throw new IllegalArgumentException("coursesNeeded must be at least 1");
        this.type = type;
        this.description = description;
        this.coursesNeeded = coursesNeeded;
    }

    public Requirement withOptions(Collection<String> courseCodes) {
        courseOptions.addAll(courseCodes);
        return this;
    }

    public Long getId() { return id; }
    public AcademicRecord getRecord() { return record; }
    void setRecord(AcademicRecord record) { this.record = record; }
    public RequirementType getType() { return type; }
    public String getDescription() { return description; }
    public int getCoursesNeeded() { return coursesNeeded; }
    public Tag getTag() { return tag; }
    public void setTag(Tag tag) { this.tag = tag; }
    public Set<String> getCourseOptions() { return courseOptions; }
}
