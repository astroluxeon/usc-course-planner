package com.astroluxeon.usccourseplanner.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * STARS prints a course's suffix letters in a column of its own and does not always
 * print all of them, so a STARS row is often a letter or two short of the catalog's
 * code. These cases are taken from a real report against the Spring 2027 catalog.
 */
class CatalogCourseTitleResolverTest {

    @Test
    void matchesACatalogCodeThatCarriesMoreSuffixLetters() {
        assertThat(CatalogCourseTitleResolver.isSameCourseWithSuffix("PHYS 152", "PHYS 152L")).isTrue();
        assertThat(CatalogCourseTitleResolver.isSameCourseWithSuffix("PHYS 151L", "PHYS 151Lg")).isTrue();
        assertThat(CatalogCourseTitleResolver.isSameCourseWithSuffix("MUSC 200", "MUSC 200mgw")).isTrue();
        assertThat(CatalogCourseTitleResolver.isSameCourseWithSuffix("AMST 211", "AMST 211g")).isTrue();
    }

    @Test
    void doesNotMatchADifferentCourse() {
        assertThat(CatalogCourseTitleResolver.isSameCourseWithSuffix("CSCI 10", "CSCI 103")).isFalse();
        assertThat(CatalogCourseTitleResolver.isSameCourseWithSuffix("MATH 22", "MATH 225")).isFalse();
        assertThat(CatalogCourseTitleResolver.isSameCourseWithSuffix("EE 10", "EE 109L")).isFalse();
    }

    /** The same code is handled by the exact lookup, so it is not a suffix match. */
    @Test
    void doesNotCountAnIdenticalCodeAsASuffixMatch() {
        assertThat(CatalogCourseTitleResolver.isSameCourseWithSuffix("CSCI 201", "CSCI 201")).isFalse();
    }

    @Test
    void ignoresNullAndUnrelatedCodes() {
        assertThat(CatalogCourseTitleResolver.isSameCourseWithSuffix("CSCI 201", null)).isFalse();
        assertThat(CatalogCourseTitleResolver.isSameCourseWithSuffix("CSCI 201", "CSCI 270")).isFalse();
    }
}
