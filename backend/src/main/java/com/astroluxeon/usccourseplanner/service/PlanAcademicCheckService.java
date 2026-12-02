package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest;
import com.astroluxeon.usccourseplanner.dto.plan.PlanIssue;
import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.model.CourseEligibility;
import com.astroluxeon.usccourseplanner.repository.AcademicRecordRepository;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Applies the same in-progress-as-passing eligibility policy to manually edited and saved schedules. */
@Service
public class PlanAcademicCheckService {
    private final AcademicRecordRepository records;
    private final CourseRepository courses;
    private final PrerequisiteService prerequisites;
    public PlanAcademicCheckService(AcademicRecordRepository records, CourseRepository courses, PrerequisiteService prerequisites) {
        this.records = records; this.courses = courses; this.prerequisites = prerequisites;
    }

    @Transactional(readOnly = true)
    public List<PlanIssue> issues(List<PlanCheckRequest.Course> selected, UUID userId) {
        if (userId == null || selected.isEmpty()) return List.of();
        var record = records.findByUserId(userId);
        if (record.isEmpty()) return List.of(issue(PlanIssue.Kind.ACADEMIC_RECORD_MISSING, List.of(),
                "Upload your STARS report to verify this schedule's prerequisites and completed courses."));
        List<PlanIssue> issues = new ArrayList<>();
        for (String id : selected.stream().map(c -> PreferencesNormalizer.courseKey(c.courseId())).distinct().toList()) {
            var course = courses.findByCodeIgnoreCase(id);
            if (course.isEmpty()) continue;
            Course catalog = course.get();
            CourseEligibility result = prerequisites.evaluate(record.get(), catalog.getCode(),
                    catalog.getPrerequisites().stream().map(Course::getCode).toList());
            if (result.recordedStatus() != null) issues.add(issue(PlanIssue.Kind.ALREADY_RECORDED,
                    List.of(catalog.getCode()), catalog.getCode() + " is already completed, transferred, or in progress on your record."));
            if (!result.missingPrerequisiteCourseIds().isEmpty()) issues.add(issue(PlanIssue.Kind.MISSING_PREREQUISITE,
                    List.of(catalog.getCode()), catalog.getCode() + " requires "
                            + String.join(", ", result.missingPrerequisiteCourseIds().stream().sorted().toList()) + "."));
        }
        return issues;
    }

    private static PlanIssue issue(PlanIssue.Kind kind, List<String> courseIds, String message) {
        return new PlanIssue(kind.severity(), kind, courseIds, List.of(), List.of(), null, null, message);
    }
}
