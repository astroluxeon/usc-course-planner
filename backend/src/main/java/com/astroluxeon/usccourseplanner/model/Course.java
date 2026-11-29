package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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
@Getter
@Setter
@NoArgsConstructor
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

    /** Optional planning metadata; per-student progress is stored in RecordCourse. */
    @Transient
    private CourseStatus courseStatus;

    @Transient
    private List<RequirementType> requirementTypes = new ArrayList<>();

    /** Optional planning hint; persisted offerings are represented by sections. */
    @Transient
    private List<Term> offeredTerms = new ArrayList<>();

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
}
