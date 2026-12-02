package com.astroluxeon.usccourseplanner.service.catalog;

import java.util.List;

/**
 * Shape of a catalog JSON file (see src/main/resources/catalog/catalog.json
 * and docs/catalog-updates.md). One file = one term's catalog.
 */
public record CatalogFile(String term, int year, List<TagEntry> tags, List<CourseEntry> courses,
                          Boolean completeTerm) {

    public CatalogFile {
        completeTerm = Boolean.TRUE.equals(completeTerm);
    }

    /** Existing files are partial updates: omitted courses/section lists keep their offerings. */
    public CatalogFile(String term, int year, List<TagEntry> tags, List<CourseEntry> courses) {
        this(term, year, tags, courses, false);
    }

    public record TagEntry(String name, String description) {}

    public record CourseEntry(
            String code,
            String title,
            int units,
            String department,
            String description,
            List<String> tags,
            List<String> prerequisites,
            List<SectionEntry> sections) {}

    /** type: LECTURE/DISCUSSION/LAB/QUIZ (or LEC/DIS/QZ). */
    public record SectionEntry(
            Integer id,
            String type,
            String instructor,
            Integer capacity,
            List<MeetingEntry> meetings) {}

    /** days: ["MON","WED"] or full names; start/end: "HH:mm", 24-hour. */
    public record MeetingEntry(List<String> days, String start, String end, String location) {}
}
