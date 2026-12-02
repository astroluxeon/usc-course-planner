package com.astroluxeon.usccourseplanner.controller;

import com.astroluxeon.usccourseplanner.dto.plan.SavePlanRequest;
import com.astroluxeon.usccourseplanner.dto.plan.SavedPlanResponse;
import com.astroluxeon.usccourseplanner.service.CurrentUserService;
import com.astroluxeon.usccourseplanner.service.SavedPlanService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/plans")
public class SavedPlanController {
    private final SavedPlanService plans;
    private final CurrentUserService current;
    public SavedPlanController(SavedPlanService plans, CurrentUserService current) { this.plans = plans; this.current = current; }

    @GetMapping
    public List<SavedPlanResponse> list() { return plans.list(current.requireUserId()); }

    @GetMapping("/current")
    public ResponseEntity<SavedPlanResponse> current() {
        return plans.current(current.requireUserId()).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{id}")
    public SavedPlanResponse get(@PathVariable long id) { return plans.get(current.requireUserId(), id); }

    @PostMapping
    public ResponseEntity<SavedPlanResponse> create(@Valid @RequestBody SavePlanRequest request) {
        SavedPlanResponse saved = plans.create(current.requireUserId(), request);
        return ResponseEntity.created(URI.create("/api/plans/" + saved.id())).body(saved);
    }

    @PutMapping("/{id}")
    public SavedPlanResponse update(@PathVariable long id, @Valid @RequestBody SavePlanRequest request) {
        return plans.update(current.requireUserId(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        plans.delete(current.requireUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/sections/{sectionId}")
    public SavedPlanResponse removeSection(@PathVariable long id, @PathVariable int sectionId) {
        return plans.removeSection(current.requireUserId(), id, sectionId);
    }
}
