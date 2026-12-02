package com.astroluxeon.usccourseplanner.service;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.WEDNESDAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest.Course;
import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest.Meeting;
import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest.Section;
import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckResponse;
import com.astroluxeon.usccourseplanner.dto.plan.PlanIssue;
import com.astroluxeon.usccourseplanner.dto.preferences.NormalizedPreferences;
import com.astroluxeon.usccourseplanner.exception.InvalidPreferencesException;
import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.PlanRepository;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import com.astroluxeon.usccourseplanner.repository.TagRepository;
import jakarta.persistence.EntityManager;
import java.io.InputStream;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import tools.jackson.databind.ObjectMapper;

/**
 * Fills plans in from the real sample catalog (catalog/catalog.json) on H2. Like
 * CourseDataServiceTest, this focused slice creates its catalog schema from the entities.
 */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
class PlanCatalogResolverTest {

    @TestConfiguration
    @EnableJpaRepositories(
            basePackageClasses = CourseRepository.class,
            includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                    classes = {CourseRepository.class, SectionRepository.class, TagRepository.class, PlanRepository.class}))
    static class CatalogRepositoriesOnly {
    }

    @Autowired CourseRepository courses;
    @Autowired SectionRepository sections;
    @Autowired TagRepository tags;
    @Autowired PlanRepository plans;
    @Autowired EntityManager em;

    PlanCatalogResolver resolver;

    @BeforeEach
    void loadCatalog() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/catalog/catalog.json")) {
            new CourseDataService(courses, sections, tags, plans, new ObjectMapper()).importCatalog(in);
        }
        em.flush();
        em.clear();
        resolver = new PlanCatalogResolver(courses, sections);
    }

    /** What the plan generator returns: course and section ids only. */
    private static Course idsOnly(String courseId, String... sectionIds) {
        return new Course(courseId, null, null,
                java.util.Arrays.stream(sectionIds).map(id -> new Section(id, null, null)).toList());
    }

    @Test
    void fillsInNameUnitsTypeAndMeetingsFromIdsAlone() {
        List<Course> resolved = resolver.resolve(List.of(idsOnly("CSCI 270", "29940")));

        Course csci270 = resolved.getFirst();
        assertThat(csci270.name()).isEqualTo("Introduction to Algorithms and Theory of Computing");
        assertThat(csci270.units()).isEqualTo(4.0);
        Section section = csci270.sections().getFirst();
        assertThat(section.sectionId()).isEqualTo("29940");
        assertThat(section.type()).isEqualTo(SectionType.LECTURE);
        // Stored as one row per day; returned as one Mon/Wed meeting.
        assertThat(section.meetings()).containsExactly(
                new Meeting(List.of(MONDAY, WEDNESDAY), LocalTime.of(12, 0), LocalTime.of(13, 50)));
    }

    @Test
    void lectureAndLabAreBothFilledIn() {
        Course csci103 = resolver.resolve(List.of(idsOnly("CSCI 103L", "29901", "29905"))).getFirst();
        assertThat(csci103.sections()).extracting(Section::type)
                .containsExactly(SectionType.LECTURE, SectionType.LAB);
        assertThat(csci103.sections().get(1).meetings()).containsExactly(
                new Meeting(List.of(FRIDAY), LocalTime.of(12, 0), LocalTime.of(13, 50)));
    }

    @Test
    void normalizesTheCourseIdBeforeLookingItUp() {
        Course resolved = resolver.resolve(List.of(idsOnly("csci-201", "29930"))).getFirst();
        assertThat(resolved.courseId()).isEqualTo("CSCI 201");
        assertThat(resolved.units()).isEqualTo(4.0);
    }

    @Test
    void keepsWhatTheRequestAlreadySent() {
        Meeting custom = new Meeting(List.of(FRIDAY), LocalTime.of(8, 0), LocalTime.of(9, 0));
        Course sent = new Course("CSCI 270", "My name", 2.0,
                List.of(new Section("29940", SectionType.DISCUSSION, List.of(custom))));

        Course resolved = resolver.resolve(List.of(sent)).getFirst();
        assertThat(resolved.name()).isEqualTo("My name");
        assertThat(resolved.units()).isEqualTo(2.0);
        assertThat(resolved.sections().getFirst().meetings()).containsExactly(custom);
    }

    @Test
    void courseOutsideTheCatalogWorksWhenEverythingIsSent() {
        Course math = new Course("MATH 225", "Linear Algebra", 4.0,
                List.of(new Section("39550", SectionType.LECTURE, List.of())));
        assertThat(resolver.resolve(List.of(math))).containsExactly(math);
    }

    @Test
    void catalogSectionConflictsWithASentSection() {
        // CSCI 270 meets MW 12:00-13:50 in the catalog; MATH 225 isn't in it, so its times are sent.
        Course math = new Course("MATH 225", null, 4.0, List.of(new Section("39550", SectionType.LECTURE,
                List.of(new Meeting(List.of(MONDAY, WEDNESDAY, FRIDAY), LocalTime.of(13, 0), LocalTime.of(13, 50))))));

        PlanCheckResponse r = PlanCheckService.check(
                resolver.resolve(List.of(idsOnly("CSCI 270", "29940"), math)), NormalizedPreferences.NONE);

        PlanIssue conflict = r.issues().getFirst();
        assertThat(conflict.kind()).isEqualTo(PlanIssue.Kind.TIME_CONFLICT);
        assertThat(conflict.sectionIds()).containsExactly("29940", "39550");
        assertThat(conflict.days()).containsExactly(MONDAY, WEDNESDAY);
        assertThat(conflict.start()).isEqualTo(LocalTime.of(13, 0));
    }

    @Test
    void wholeGeneratedPlanFromIdsHasNoConflicts() {
        PlanCheckResponse r = PlanCheckService.check(resolver.resolve(List.of(
                idsOnly("CSCI 270", "29940"),
                idsOnly("CSCI 201", "29930"),
                idsOnly("CSCI 170", "29920"),
                idsOnly("WRIT 150", "64001"))), NormalizedPreferences.NONE);

        assertThat(r.valid()).isTrue();
        assertThat(r.totalUnits()).isEqualTo(16);
        assertThat(r.issues()).isEmpty();
        assertThat(r.courses()).allSatisfy(c -> assertThat(c.sections().getFirst().meetings()).isNotEmpty());
    }

    @Test
    void unknownSectionIsRejected() {
        assertThatThrownBy(() -> resolver.resolve(List.of(idsOnly("CSCI 201", "12345"))))
                .isInstanceOf(InvalidPreferencesException.class)
                .hasMessage("Section 12345 isn't in the course catalog. Include its meetings or pick another section.");
    }

    @Test
    void nonNumericSectionIdIsRejected() {
        assertThatThrownBy(() -> resolver.resolve(List.of(idsOnly("CSCI 201", "abc"))))
                .isInstanceOf(InvalidPreferencesException.class)
                .hasMessageContaining("Section abc isn't in the course catalog");
    }

    @Test
    void sectionOfAnotherCourseIsRejected() {
        assertThatThrownBy(() -> resolver.resolve(List.of(idsOnly("CSCI 201", "29940"))))
                .isInstanceOf(InvalidPreferencesException.class)
                .hasMessage("Section 29940 belongs to CSCI 270, not CSCI 201.");
    }

    @Test
    void unknownCourseWithoutUnitsIsRejected() {
        assertThatThrownBy(() -> resolver.resolve(List.of(idsOnly("ZZZ 101"))))
                .isInstanceOf(InvalidPreferencesException.class)
                .hasMessage("ZZZ 101 isn't in the course catalog, so its units must be included.");
    }
}
