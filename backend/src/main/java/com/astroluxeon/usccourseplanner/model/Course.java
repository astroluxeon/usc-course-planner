package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** Represents a course and its catalog information. */
@Getter
@Setter
public class Course {
    private String courseName;
    private String courseID;
    private CourseStatus courseStatus;
    private String department;
    private List<RequirementType> requirementTypes = new ArrayList<>();
    private List<Term> offeredTerms = new ArrayList<>();
    private double units;
    private List<String> prerequisiteCourseIDs = new ArrayList<>();
    private String description;
    private List<Section> sections = new ArrayList<>();
}
