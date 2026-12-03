package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.plan.*;
import com.astroluxeon.usccourseplanner.model.Plan;
import com.astroluxeon.usccourseplanner.model.Section;
import com.astroluxeon.usccourseplanner.repository.PlanRepository;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Saved schedules are scoped to their owner and always resolve sections from the current catalog. */
@Service
public class SavedPlanService {
    private final PlanRepository plans;
    private final SectionRepository sections;
    private final PlanCheckService checks;
    private final PublishedTermService terms;

    public SavedPlanService(PlanRepository plans, SectionRepository sections, PlanCheckService checks, PublishedTermService terms) {
        this.plans = plans;
        this.sections = sections;
        this.checks = checks;
        this.terms = terms;
    }

    @Transactional(readOnly = true)
    public List<SavedPlanResponse> list(UUID userId) {
        var available = terms.available().stream().map(t -> t.termCode()).collect(Collectors.toSet());
        return plans.findByUserIdOrderByUpdatedAtDesc(userId).stream()
                .filter(p -> available.contains(DatabasePlanningInputSource.termCode(p.getTerm(), p.getYear())))
                .map(this::response).toList();
    }

    @Transactional(readOnly = true)
    public Optional<SavedPlanResponse> current(UUID userId) {
        return list(userId).stream().findFirst();
    }

    @Transactional(readOnly = true)
    public SavedPlanResponse get(UUID userId, long id) {
        Plan plan = require(userId, id);
        terms.requireAvailable(plan.getTerm(), plan.getYear());
        return response(plan);
    }

    @Transactional
    public SavedPlanResponse create(UUID userId, SavePlanRequest request) {
        Plan plan = new Plan(userId, request.name(), request.term(), request.year());
        replace(plan, request);
        return response(plans.saveAndFlush(plan));
    }

    @Transactional
    public SavedPlanResponse update(UUID userId, long id, SavePlanRequest request) {
        Plan plan = require(userId, id);
        replace(plan, request);
        return response(plans.saveAndFlush(plan));
    }

    @Transactional
    public void delete(UUID userId, long id) { plans.delete(require(userId, id)); }

    @Transactional
    public SavedPlanResponse removeSection(UUID userId, long id, int sectionId) {
        Plan plan = require(userId, id);
        plan.removeSection(sectionId);
        return response(plans.saveAndFlush(plan));
    }

    private Plan require(UUID userId, long id) {
        return plans.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found"));
    }

    private void replace(Plan plan, SavePlanRequest request) {
        terms.requireAvailable(request.term(), request.year());
        Set<Integer> ids = new HashSet<>(request.sectionIds());
        if (ids.size() != request.sectionIds().size()) throw new IllegalArgumentException("Section IDs must be distinct");
        List<Section> selected = sections.findAllById(ids);
        if (selected.size() != ids.size()) throw new IllegalArgumentException("A selected section is no longer in the catalog");
        Set<String> courseTypes = new HashSet<>();
        for (Section section : selected) {
            if (!courseTypes.add(section.getCourse().getCode() + ":" + section.getType())) {
                throw new IllegalArgumentException("Choose only one section of each type for a course");
            }
        }
        plan.replace(request.name(), request.term(), request.year(), selected);
        if (Boolean.TRUE.equals(request.reviewed())) plan.clearReview();
    }

    private SavedPlanResponse response(Plan plan) {
        List<PlanCheckRequest.Course> courses = plan.getSections().stream()
                .collect(Collectors.groupingBy(s -> s.getCourse().getCode())).entrySet().stream()
                .sorted(java.util.Map.Entry.comparingByKey())
                .map(entry -> new PlanCheckRequest.Course(entry.getKey(), null, null, entry.getValue().stream()
                        .sorted(Comparator.comparing(Section::getId))
                        .map(s -> new PlanCheckRequest.Section(String.valueOf(s.getId()), null, null)).toList())).toList();
        return new SavedPlanResponse(plan.getId(), plan.getName(), plan.getTerm(), plan.getYear(), plan.totalUnits(),
                plan.isNeedsReview(), plan.getUpdatedAt(), plan.getSections().stream()
                .sorted(Comparator.comparing(Section::getId)).map(CatalogSectionResponse::from).toList(),
                checks.check(new PlanCheckRequest(courses, null, plan.getTerm(), plan.getYear()), plan.getUserId()));
    }
}
