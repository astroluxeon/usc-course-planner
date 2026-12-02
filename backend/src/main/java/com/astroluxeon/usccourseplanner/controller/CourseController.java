package com.astroluxeon.usccourseplanner.controller;

import com.astroluxeon.usccourseplanner.dto.CourseSearchResult;
import com.astroluxeon.usccourseplanner.service.CourseSearchService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/courses")
public class CourseController {

    private final CourseSearchService courseSearchService;

    public CourseController(CourseSearchService courseSearchService) {
        this.courseSearchService = courseSearchService;
    }

    @GetMapping
    public List<CourseSearchResult> searchCourses(
        @RequestParam(name = "query", required = false) String query,
        @RequestParam(name = "department", required = false) String department,
        @RequestParam(name = "term", required = false) String term
    ) {
        return courseSearchService.search(query, department, term);
    }
}