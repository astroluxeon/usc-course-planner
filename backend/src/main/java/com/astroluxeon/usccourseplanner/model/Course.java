package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.Term;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "courses")
public class Course {

    @Id
    @Column(name = "course_id", length = 16)
    private String courseID;

    @Column(name = "course_name", nullable = false, length = 255)
    private String courseName;

    @Column(name = "department", nullable = false, length = 8)
    private String department;

    @Column(name = "units", nullable = false, precision = 3, scale = 1)
    private BigDecimal units;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @ElementCollection
    @CollectionTable(
        name = "course_terms",
        joinColumns = @JoinColumn(name = "course_id")
    )
    @Enumerated(EnumType.STRING)
    @Column(name = "term", nullable = false)
    private Set<Term> offeredTerms = new HashSet<>();

    protected Course() {
        // Required by JPA.
    }

    public String getCourseID() {
        return courseID;
    }

    public String getCourseName() {
        return courseName;
    }

    public String getDepartment() {
        return department;
    }

    public BigDecimal getUnits() {
        return units;
    }

    public String getDescription() {
        return description;
    }

    public Set<Term> getOfferedTerms() {
        return offeredTerms;
    }
}