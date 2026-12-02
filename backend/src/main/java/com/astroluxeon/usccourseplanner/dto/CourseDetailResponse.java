package com.astroluxeon.usccourseplanner.dto;

import com.astroluxeon.usccourseplanner.dto.plan.CatalogSectionResponse;
import java.util.List;

public record CourseDetailResponse(String courseID, String courseName, String department, int units,
                                   String description, List<String> prerequisiteCourseIds, List<String> tags,
                                   List<CatalogSectionResponse> sections) {}
