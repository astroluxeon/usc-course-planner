package com.astroluxeon.usccourseplanner.dto.plan;

import com.astroluxeon.usccourseplanner.model.enums.Term;
import java.time.LocalDateTime;
import java.util.List;

public record SavedPlanResponse(Long id, String name, Term term, int year, int totalUnits,
                                boolean needsReview, LocalDateTime updatedAt,
                                List<CatalogSectionResponse> sections, PlanCheckResponse check) {}
