package com.astroluxeon.usccourseplanner.model;

import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Represents a course and its catalog information, e.g. "CSCI 201".
 * The course code is the primary key (CourseRepository uses String IDs).
 */
@Entity
@Table(name = "courses")
public class Course {

    /** Department + number with one space, uppercase, e.g. "CSCI 201" or "CSCI 103L". */
    @Id
    @Column(length = 20)
    private String code;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false)
    private int units;

    @Column(length = 10)
    private String department;

    @Column(columnDefinition = "TEXT")
    private String description;

    /** Labels used to match courses to requirements, e.g. "CS-CORE", "GE-A". */
    @ManyToMany
    @JoinTable(name = "course_tags",
            joinColumns = @JoinColumn(name = "course_code"),
            inverseJoinColumns = @JoinColumn(name = "tag_id"))
    private Set<Tag> tags = new HashSet<>();

    /** Courses that must be completed before this one. */
    @ManyToMany
    @JoinTable(name = "course_prerequisites",
            joinColumns = @JoinColumn(name = "course_code"),
            inverseJoinColumns = @JoinColumn(name = "prerequisite_code"))
    private Set<Course> prerequisites = new HashSet<>();

    @OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Section> sections = new ArrayList<>();

    protected Course() {}

    public Course(String code) {
        this.code = code;
    }

    public void addSection(Section section) {
        sections.add(section);
        section.setCourse(this);
    }

    /** Removing a section from its course deletes it (orphanRemoval). */
    public void removeSection(Section section) {
        sections.remove(section);
    }

    public String getCode() { return code; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public int getUnits() { return units; }
    public void setUnits(int units) { this.units = units; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Set<Tag> getTags() { return tags; }
    public Set<Course> getPrerequisites() { return prerequisites; }
    public List<Section> getSections() { return sections; }
}
