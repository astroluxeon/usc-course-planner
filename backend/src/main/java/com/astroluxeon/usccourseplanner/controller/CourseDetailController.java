package com.astroluxeon.usccourseplanner.controller;

import com.astroluxeon.usccourseplanner.dto.CourseDetailResponse;
import com.astroluxeon.usccourseplanner.dto.plan.CatalogSectionResponse;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.service.CourseDetailService;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/courses")
public class CourseDetailController {
    private final CourseDetailService courses;
    public CourseDetailController(CourseDetailService courses) { this.courses = courses; }

    @GetMapping("/{courseCode}")
    public CourseDetailResponse get(@PathVariable String courseCode) { return courses.get(courseCode); }

    @GetMapping("/{courseCode}/sections")
    public List<CatalogSectionResponse> sections(@PathVariable String courseCode,
            @RequestParam(required = false) Term term, @RequestParam(required = false) Integer year) {
        return courses.sections(courseCode, term, year);
    }
}
