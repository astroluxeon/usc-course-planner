package com.astroluxeon.usccourseplanner.dto;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import java.util.List;

public record CourseEligibilityResponse(String courseId, CourseStatus recordedStatus,
                                        boolean eligible, List<String> missingPrerequisiteCourseIds) {}
