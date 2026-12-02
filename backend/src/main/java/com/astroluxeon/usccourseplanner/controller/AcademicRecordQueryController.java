package com.astroluxeon.usccourseplanner.controller;

import com.astroluxeon.usccourseplanner.dto.AcademicRecordResponse;
import com.astroluxeon.usccourseplanner.dto.CourseEligibilityResponse;
import com.astroluxeon.usccourseplanner.service.AcademicRecordQueryService;
import com.astroluxeon.usccourseplanner.service.CurrentUserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/academic-record")
public class AcademicRecordQueryController {
    private final AcademicRecordQueryService records;
    private final CurrentUserService current;
    public AcademicRecordQueryController(AcademicRecordQueryService records, CurrentUserService current) {
        this.records = records;
        this.current = current;
    }

    @GetMapping
    public ResponseEntity<AcademicRecordResponse> get() {
        return records.get(current.requireUserId()).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/eligibility")
    public CourseEligibilityResponse eligibility(@RequestParam String courseId,
            @RequestParam(defaultValue = "true") boolean assumeInProgressCompleted) {
        return records.eligibility(current.requireUserId(), courseId, assumeInProgressCompleted);
    }
}
