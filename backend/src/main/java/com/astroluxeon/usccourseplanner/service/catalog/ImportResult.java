package com.astroluxeon.usccourseplanner.service.catalog;

import java.util.List;

/** Summary of one catalog import. */
public record ImportResult(
        String term,
        int tags,
        int coursesCreated,
        int coursesUpdated,
        int sectionsUpserted,
        int sectionsRemoved,
        List<String> warnings) {}
