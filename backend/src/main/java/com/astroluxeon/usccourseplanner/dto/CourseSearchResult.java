package com.astroluxeon.usccourseplanner.dto;

import com.astroluxeon.usccourseplanner.model.enums.Term;

import java.math.BigDecimal;
import java.util.List;

public record CourseSearchResult(
    String courseID,
    String courseName,
    String department,
    BigDecimal units,
    String description,
    List<Term> offeredTerms
) {
}