package com.astroluxeon.usccourseplanner.controller;

import com.astroluxeon.usccourseplanner.planner.GeneratePlanRequest;
import com.astroluxeon.usccourseplanner.planner.GeneratedPlan;
import com.astroluxeon.usccourseplanner.service.PlanService;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/plans")
public class PlanController {

    private final PlanService planService;

    public PlanController(PlanService planService) {
        this.planService = planService;
    }

    @PostMapping("/generate")
    public GeneratedPlan generate(@RequestBody GeneratePlanRequest request) {
        // TODO: pass the user id once auth exists.
        return planService.buildPlan(null, request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
