package com.astroluxeon.usccourseplanner.controller;

import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest;
import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckResponse;
import com.astroluxeon.usccourseplanner.security.AuthenticatedUser;
import com.astroluxeon.usccourseplanner.service.CurrentUserService;
import com.astroluxeon.usccourseplanner.service.PlanCheckService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * POST /api/plans/check: finds conflicts in one term of a plan. Read-only; nothing is saved.
 * Kept apart from PlanController, which owns generating and saving plans.
 */
@RestController
@RequestMapping("/api/plans")
public class PlanCheckController {

    private final PlanCheckService planCheckService;
    private final CurrentUserService currentUserService;

    public PlanCheckController(PlanCheckService planCheckService, CurrentUserService currentUserService) {
        this.planCheckService = planCheckService;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/check")
    public PlanCheckResponse check(@Valid @RequestBody PlanCheckRequest request) {
        return planCheckService.check(request,
                currentUserService.currentUser().map(AuthenticatedUser::getId).orElse(null));
    }
}
