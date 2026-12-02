package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.AcademicRecordResponse;
import com.astroluxeon.usccourseplanner.dto.CourseEligibilityResponse;
import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.model.CourseEligibility;
import com.astroluxeon.usccourseplanner.repository.AcademicRecordRepository;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AcademicRecordQueryService {
    private final AcademicRecordRepository records;
    private final CourseRepository courses;
    private final PrerequisiteService prerequisites;

    public AcademicRecordQueryService(AcademicRecordRepository records, CourseRepository courses, PrerequisiteService prerequisites) {
        this.records = records;
        this.courses = courses;
        this.prerequisites = prerequisites;
    }

    @Transactional(readOnly = true)
    public Optional<AcademicRecordResponse> get(UUID userId) {
        return records.findByUserId(userId).map(record -> new AcademicRecordResponse(record.getId(), record.getMajor(),
                record.getMinor(), record.getUpdatedAt(), record.getCourses().stream()
                .map(c -> new AcademicRecordResponse.RecordedCourse(c.getCourseId(), c.getCourseStatus(), c.getTitle(),
                        c.getUnits(), c.getTerm(), c.getTermYear()))
                .sorted(Comparator.comparing(AcademicRecordResponse.RecordedCourse::courseId)).toList(),
                record.getRequired().stream().map(r -> new AcademicRecordResponse.UnmetRequirement(r.getId(),
                        r.getRequirementType(), r.getDescription(), r.getCoursesNeeded(), r.getUnitsNeeded(),
                        r.getTag() == null ? null : r.getTag().getName(), java.util.List.copyOf(r.getCourseOptions()))).toList()));
    }

    @Transactional(readOnly = true)
    public CourseEligibilityResponse eligibility(UUID userId, String courseId, boolean assumeInProgressCompleted) {
        AcademicRecord record = records.findByUserId(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Upload your STARS report to check eligibility"));
        Course course = courses.findByCodeIgnoreCase(PreferencesNormalizer.courseKey(courseId)).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        CourseEligibility result = prerequisites.evaluate(record, course.getCode(),
                course.getPrerequisites().stream().map(Course::getCode).toList(), assumeInProgressCompleted);
        return new CourseEligibilityResponse(result.courseId(), result.recordedStatus(), result.isEligible(),
                result.missingPrerequisiteCourseIds().stream().sorted().toList());
    }
}
