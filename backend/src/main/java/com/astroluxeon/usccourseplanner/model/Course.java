package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/** Represents a course and its catalog information. */
@Getter
@Setter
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
}
