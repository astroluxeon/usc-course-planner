package com.astroluxeon.usccourseplanner.controller;

import com.astroluxeon.usccourseplanner.planner.GeneratePlanRequest;
import com.astroluxeon.usccourseplanner.planner.GeneratedPlan;
import com.astroluxeon.usccourseplanner.service.CurrentUserService;
import com.astroluxeon.usccourseplanner.service.PlanService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/plans")
public class PlanController {

    private final PlanService planService;
    private final CurrentUserService currentUserService;

    public PlanController(PlanService planService, CurrentUserService currentUserService) {
        this.planService = planService;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/generate")
    public GeneratedPlan generate(@RequestBody GeneratePlanRequest request) {
        return planService.buildPlan(currentUserService.requireUserId(), request);
    }
}
