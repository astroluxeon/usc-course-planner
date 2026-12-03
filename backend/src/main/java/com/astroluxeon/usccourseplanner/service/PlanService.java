package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.planner.GeneratePlanRequest;
import com.astroluxeon.usccourseplanner.planner.GeneratedPlan;
import com.astroluxeon.usccourseplanner.planner.PlanGenerator;
import com.astroluxeon.usccourseplanner.planner.PlanOptions;
import com.astroluxeon.usccourseplanner.planner.PlanningInput;
import com.astroluxeon.usccourseplanner.planner.PlanningInputSource;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PlanService {

    private final PlanningInputSource inputSource;
    private final PublishedTermService terms;
    private final PlanGenerator generator = new PlanGenerator();

    public PlanService(PlanningInputSource inputSource, PublishedTermService terms) {
        this.inputSource = inputSource;
        this.terms = terms;
    }

    public GeneratedPlan buildPlan(UUID userId, GeneratePlanRequest request) {
        if (request == null || request.startTerm() == null) {
            throw new IllegalArgumentException("startTerm is required, e.g. 20271 for Spring 2027");
        }
        int numTerms = request.numTerms() == null ? 1 : request.numTerms();
        PlanOptions options = new PlanOptions(request.startTerm(), numTerms);
        terms.requireAvailable(request.startTerm());
        PlanningInput input = request.input() != null ? request.input() : inputSource.load(userId);
        return generator.generate(input, options);
    }
}
