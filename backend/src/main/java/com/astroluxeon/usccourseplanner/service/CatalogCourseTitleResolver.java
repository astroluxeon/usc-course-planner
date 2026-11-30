package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.parser.CourseTitleResolver;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;

import java.util.HashMap;
import java.util.Map;

/**
 * Resolves full course titles from the course catalog in the database.
 *
 * STARS truncates its title column at 29 characters, so "Principles of Software
 * Development" arrives as "Principles of Software Develo". The course code survives
 * intact, so the catalog (loaded from classes.usc.edu data by
 * {@link CourseDataService}) is what restores the real title.
 *
 * One instance per upload: the small cache exists so that a course listed under
 * five different requirements is still only one query.
 */
public class CatalogCourseTitleResolver implements CourseTitleResolver {

    private final CourseRepository courses;
    private final Map<String, String> cache = new HashMap<>();

    public CatalogCourseTitleResolver(CourseRepository courses) {
        this.courses = courses;
    }

    @Override
    public String titleFor(String code) {
        if (code == null || code.isBlank()) return null;
        return cache.computeIfAbsent(code, key ->
                courses.findById(key).map(course -> course.getTitle()).orElse(null));
    }
}
