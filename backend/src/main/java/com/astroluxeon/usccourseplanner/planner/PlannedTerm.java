package com.astroluxeon.usccourseplanner.planner;

import com.astroluxeon.usccourseplanner.model.enums.Term;
import java.util.List;

public record PlannedTerm(int termCode, Term term, int year, List<PlannedCourse> courses, double totalUnits) {
}
