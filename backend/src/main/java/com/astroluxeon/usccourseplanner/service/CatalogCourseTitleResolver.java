package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.parser.CourseTitleResolver;
import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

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

    /** A bare code with no suffix letters, e.g. "PHYS 152". */
    private static final Pattern BARE_CODE = Pattern.compile("[A-Z]{2,5} \\d{3}");

    private final CourseRepository courses;
    private final Map<String, String> cache = new HashMap<>();

    public CatalogCourseTitleResolver(CourseRepository courses) {
        this.courses = courses;
    }

    @Override
    public String titleFor(String code) {
        if (code == null || code.isBlank()) return null;
        return cache.computeIfAbsent(code, this::lookUp);
    }

    private String lookUp(String code) {
        String exact = courses.findById(code).map(Course::getTitle).orElse(null);
        if (exact != null) return exact;
        if (!BARE_CODE.matcher(code).matches()) return null;

        // The code carries no suffix, so the catalog's version may have one. Accept a
        // match only when the department and number identify exactly one course: two
        // candidates mean we would be guessing which the student actually took.
        List<Course> suffixed = courses.findByCodeStartingWith(code).stream()
                .filter(course -> isSameCourseWithSuffix(code, course.getCode()))
                .toList();
        return suffixed.size() == 1 ? suffixed.get(0).getTitle() : null;
    }

    /** True when candidate is the bare code plus suffix letters and nothing else. */
    static boolean isSameCourseWithSuffix(String bare, String candidate) {
        if (candidate == null || !candidate.startsWith(bare)) return false;
        String rest = candidate.substring(bare.length());
        return !rest.isEmpty() && rest.chars().allMatch(Character::isLetter);
    }
}
