package com.astroluxeon.usccourseplanner.parser;

/**
 * Looks up a course's full title by code, so the parser can repair the titles
 * STARS cuts off at 29 characters.
 *
 * Kept as an interface so {@link STARSReportParser} stays free of Spring and the
 * database and can be unit tested with a map.
 */
public interface CourseTitleResolver {

    /**
     * @param code a normalized course code, e.g. "CSCI 103L"
     * @return the catalog title, or null if the catalog doesn't have this course
     */
    String titleFor(String code);

    /** Resolver that knows nothing; titles stay as STARS printed them. */
    static CourseTitleResolver none() {
        return code -> null;
    }
}
