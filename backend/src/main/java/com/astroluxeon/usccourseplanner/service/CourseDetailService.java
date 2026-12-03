package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.CourseDetailResponse;
import com.astroluxeon.usccourseplanner.dto.plan.CatalogSectionResponse;
import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.model.Tag;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CourseDetailService {
    private final CourseRepository courses;
    private final PublishedTermService terms;

    public CourseDetailService(CourseRepository courses, PublishedTermService terms) { this.courses = courses; this.terms = terms; }

    @Transactional(readOnly = true)
    public CourseDetailResponse get(String code) {
        Course course = requireCourse(code);
        return new CourseDetailResponse(course.getCode(), course.getTitle(), course.getDepartment(), course.getUnits(),
                course.getDescription(), course.getPrerequisites().stream().map(Course::getCode).sorted().toList(),
                course.getTags().stream().map(Tag::getName).sorted().toList(), sections(course, null, null));
    }

    @Transactional(readOnly = true)
    public List<CatalogSectionResponse> sections(String code, Term term, Integer year) {
        if (term != null && year != null) terms.requireAvailable(term, year);
        return sections(requireCourse(code), term, year);
    }

    private Course requireCourse(String code) {
        return courses.findByCodeIgnoreCase(PreferencesNormalizer.courseKey(code))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
    }

    private List<CatalogSectionResponse> sections(Course course, Term term, Integer year) {
        var available = terms.available().stream().map(t -> t.termCode()).collect(java.util.stream.Collectors.toSet());
        return course.getSections().stream().filter(s -> term == null || s.getTerm() == term)
                .filter(s -> year == null || s.getYear() == year).map(CatalogSectionResponse::from)
                .filter(s -> available.contains(DatabasePlanningInputSource.termCode(s.term(), s.year())))
                .sorted(Comparator.comparingInt(CatalogSectionResponse::year).thenComparing(CatalogSectionResponse::term)
                        .thenComparingInt(CatalogSectionResponse::sectionId)).toList();
    }
}
