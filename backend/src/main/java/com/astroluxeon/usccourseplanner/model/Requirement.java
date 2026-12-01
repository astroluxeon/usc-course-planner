package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.RequirementType;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/** An unmet STARS requirement: choose coursesNeeded distinct courses from courseOptions. */
public final class Requirement {
    private final RequirementType requirementType;
    private final String description;
    private final int coursesNeeded;
    private final List<String> courseOptions;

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
        this.courseOptions = List.copyOf(new LinkedHashSet<>(courseOptions));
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

    /** Alternatives within one requirement; separate Requirement objects are separate obligations. */
    public List<String> getCourseOptions() {
        return courseOptions;
    }
}
