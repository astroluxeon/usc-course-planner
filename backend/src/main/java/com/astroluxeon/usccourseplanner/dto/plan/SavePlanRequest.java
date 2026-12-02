package com.astroluxeon.usccourseplanner.dto.plan;

import com.astroluxeon.usccourseplanner.model.enums.Term;
import jakarta.validation.constraints.*;
import java.util.List;

/** One term's selected catalog sections. Server-side catalog values determine ownership and units. */
public record SavePlanRequest(
        @NotBlank @Size(max = 64) String name,
        @NotNull Term term,
        @NotNull @Min(1900) @Max(2200) Integer year,
        @NotNull @Size(max = 160) List<@NotNull @Positive Integer> sectionIds,
        Boolean reviewed) {}
