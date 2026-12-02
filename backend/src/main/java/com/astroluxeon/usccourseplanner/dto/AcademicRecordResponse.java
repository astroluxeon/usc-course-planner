package com.astroluxeon.usccourseplanner.dto;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record AcademicRecordResponse(Long id, String major, String minor, LocalDateTime updatedAt,
                                     List<RecordedCourse> courses, List<UnmetRequirement> requirements) {
    public record RecordedCourse(String courseId, CourseStatus status, String title, BigDecimal units, Term term, Integer year) {}
    public record UnmetRequirement(Long id, RequirementType type, String description, int coursesNeeded,
                                  BigDecimal unitsNeeded, String tag, List<String> courseOptions) {}
}
