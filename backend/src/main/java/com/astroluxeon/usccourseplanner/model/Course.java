package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.Term;

import java.util.Collection;
import java.util.List;

/** Represents a course and its catalog information. */
public class Course {
    private String courseName;
    private String courseID;
    private CourseStatus courseStatus;
    private String department;
    private List<RequirementType> requirementTypes = List.of();
    private List<Term> offeredTerms = List.of();
    private double units;
    private List<String> prerequisiteCourseIDs = List.of();
    private String description;
    private List<Section> sections = List.of();

    public String getCourseName() {
        return courseName;
    }

    public void setCourseName(String courseName) {
        this.courseName = courseName;
    }

    public String getCourseID() {
        return courseID;
    }

    public void setCourseID(String courseID) {
        this.courseID = courseID;
    }

    public CourseStatus getCourseStatus() {
        return courseStatus;
    }

    public void setCourseStatus(CourseStatus courseStatus) {
        this.courseStatus = courseStatus;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public List<RequirementType> getRequirementTypes() {
        return requirementTypes;
    }

    public void setRequirementTypes(Collection<RequirementType> requirementTypes) {
        this.requirementTypes = List.copyOf(requirementTypes);
    }

    public List<Term> getOfferedTerms() {
        return offeredTerms;
    }

    public void setOfferedTerms(Collection<Term> offeredTerms) {
        this.offeredTerms = List.copyOf(offeredTerms);
    }

    public double getUnits() {
        return units;
    }

    public void setUnits(double units) {
        this.units = units;
    }

    public List<String> getPrerequisiteCourseIDs() {
        return prerequisiteCourseIDs;
    }

    public void setPrerequisiteCourseIDs(Collection<String> prerequisiteCourseIDs) {
        this.prerequisiteCourseIDs = List.copyOf(prerequisiteCourseIDs);
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public List<Section> getSections() {
        return sections;
    }

    public void setSections(Collection<Section> sections) {
        this.sections = List.copyOf(sections);
    }
}
