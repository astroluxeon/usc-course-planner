package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Student progress and unmet requirements populated by the STARS parser. */
public class AcademicRecord {
    private String major;
    private String minor;
    private List<RecordCourse> courses = List.of();
    private List<Requirement> required = List.of();

    public AcademicRecord() {
    }

    public AcademicRecord(String major, String minor, Collection<RecordCourse> courses,
                          Collection<Requirement> required) {
        this.major = major;
        this.minor = minor;
        setCourses(courses);
        setRequired(required);
    }

    public String getMajor() {
        return major;
    }

    public void setMajor(String major) {
        this.major = major;
    }

    public String getMinor() {
        return minor;
    }

    public void setMinor(String minor) {
        this.minor = minor;
    }

    public List<RecordCourse> getCourses() {
        return courses;
    }

    /** The parser supplies one effective status per canonical catalog course ID. */
    public void setCourses(Collection<RecordCourse> courses) {
        List<RecordCourse> snapshot = List.copyOf(Objects.requireNonNull(courses, "courses"));
        Set<String> ids = new HashSet<>();
        for (RecordCourse course : snapshot) {
            if (!ids.add(course.getCourseId())) {
                throw new IllegalArgumentException("Duplicate record course: " + course.getCourseId());
            }
        }
        this.courses = snapshot;
    }

    public List<Requirement> getRequired() {
        return required;
    }

    public void setRequired(Collection<Requirement> required) {
        this.required = List.copyOf(Objects.requireNonNull(required, "required"));
    }

    public Set<String> getCompletedCourseIds() {
        return courseIdsWithStatus(CourseStatus.COMPLETED);
    }

    public Set<String> getInProgressCourseIds() {
        return courseIdsWithStatus(CourseStatus.INPROGRESS);
    }

    public Set<String> getTransferredCourseIds() {
        return courseIdsWithStatus(CourseStatus.TRANSFERRED);
    }

    private Set<String> courseIdsWithStatus(CourseStatus status) {
        return courses.stream()
                .filter(course -> course.getCourseStatus() == status)
                .map(RecordCourse::getCourseId)
                .collect(Collectors.toUnmodifiableSet());
    }
}
