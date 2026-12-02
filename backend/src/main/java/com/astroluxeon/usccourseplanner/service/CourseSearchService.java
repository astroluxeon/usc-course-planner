package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.CourseSearchResult;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Service
public class CourseSearchService {

    private final CourseRepository courseRepository;

    public CourseSearchService(CourseRepository courseRepository) {
        this.courseRepository = courseRepository;
    }

    @Transactional(readOnly = true)
    public List<CourseSearchResult> search(
            String query,
            String department,
            String term
    ) {
        String keyword = normalize(query);
        String departmentFilter = normalize(department);
        Term termFilter = parseTerm(term);

        return courseRepository
            .search(keyword, departmentFilter, termFilter)
            .stream()
            .map(course -> new CourseSearchResult(
                course.getCode(),
                course.getTitle(),
                course.getDepartment(),
                BigDecimal.valueOf(course.getUnits()),
                course.getDescription(),
                course.getSections().stream()
                    .map(section -> section.getTerm())
                    .distinct()
                    .sorted()
                    .toList()
            ))
            .toList();
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim().toLowerCase(Locale.ROOT);
    }

    private Term parseTerm(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        try {
            return Term.valueOf(
                value.trim().toUpperCase(Locale.ROOT)
            );
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Term must be FALL, SPRING, or SUMMER"
            );
        }
    }
}