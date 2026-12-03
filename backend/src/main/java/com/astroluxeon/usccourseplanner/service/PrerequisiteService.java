package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import com.astroluxeon.usccourseplanner.model.CourseEligibility;
import com.astroluxeon.usccourseplanner.model.CourseIdentifiers;
import com.astroluxeon.usccourseplanner.model.RecordCourse;
import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Checks the design's flat prerequisite list: every listed course must be satisfied. */
@Service
public class PrerequisiteService {
    /** Assumes current in-progress courses will pass when checking prerequisites for a later term. */
    public CourseEligibility evaluate(AcademicRecord record, String courseId,
                                      Collection<String> prerequisiteCourseIds) {
        return evaluate(record, courseId, prerequisiteCourseIds, true);
    }

    /**
     * assumeInProgressCompleted is for a later term, conditional on successful completion.
     * Courses already completed, transferred, or in progress are never candidates to take again.
     */
    public CourseEligibility evaluate(AcademicRecord record, String courseId,
                                      Collection<String> prerequisiteCourseIds,
                                      boolean assumeInProgressCompleted) {
        return evaluate(statuses(record), courseId, prerequisiteCourseIds, assumeInProgressCompleted);
    }

    /**
     * Assumes in-progress courses will pass. Missing catalog entries remain unknown;
     * an explicitly empty list means no prerequisites.
     */
    public Set<String> getEligibleCourseIds(AcademicRecord record,
                                           Map<String, ? extends Collection<String>> prerequisitesByCourseId) {
        return getEligibleCourseIds(record, prerequisitesByCourseId, true);
    }

    public Set<String> getEligibleCourseIds(AcademicRecord record,
                                           Map<String, ? extends Collection<String>> prerequisitesByCourseId,
                                           boolean assumeInProgressCompleted) {
        Objects.requireNonNull(prerequisitesByCourseId, "prerequisitesByCourseId");
        Map<String, CourseStatus> statuses = statuses(record);
        Set<String> eligible = new LinkedHashSet<>();
        prerequisitesByCourseId.forEach((courseId, prerequisites) -> {
            if (evaluate(statuses, courseId, prerequisites, assumeInProgressCompleted).isEligible()) {
                eligible.add(courseId);
            }
        });
        return Set.copyOf(eligible);
    }

    private CourseEligibility evaluate(Map<String, CourseStatus> statuses, String courseId,
                                       Collection<String> prerequisiteCourseIds,
                                       boolean assumeInProgressCompleted) {
        Objects.requireNonNull(prerequisiteCourseIds, "prerequisiteCourseIds");
        Set<String> missing = new LinkedHashSet<>();
        for (String prerequisiteId : prerequisiteCourseIds) {
            if (prerequisiteId == null || prerequisiteId.isBlank()) {
                throw new IllegalArgumentException("Prerequisites must contain nonblank course IDs");
            }
            CourseStatus status = statuses.get(CourseIdentifiers.key(prerequisiteId));
            boolean satisfied = status == CourseStatus.COMPLETED || status == CourseStatus.TRANSFERRED
                    || (assumeInProgressCompleted && status == CourseStatus.INPROGRESS);
            if (!satisfied) {
                missing.add(prerequisiteId);
            }
        }
        return new CourseEligibility(courseId, statuses.get(CourseIdentifiers.key(courseId)), missing);
    }

    private Map<String, CourseStatus> statuses(AcademicRecord record) {
        Objects.requireNonNull(record, "record");
        Map<String, CourseStatus> statuses = new LinkedHashMap<>();
        for (RecordCourse course : record.getCourses()) {
            statuses.merge(CourseIdentifiers.key(course.getCourseId()), course.getCourseStatus(),
                    (old, next) -> old == CourseStatus.INPROGRESS ? next : old);
        }
        return statuses;
    }
}
