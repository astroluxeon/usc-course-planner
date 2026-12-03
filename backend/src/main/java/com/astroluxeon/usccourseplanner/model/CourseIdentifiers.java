package com.astroluxeon.usccourseplanner.model;

import java.util.Locale;
import java.util.Objects;

/** Case-independent comparison key; catalog display spelling and historical transfer IDs are retained. */
public final class CourseIdentifiers {
    private CourseIdentifiers() {}

    public static String key(String code) {
        return Objects.requireNonNull(code, "course code").trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }
}
