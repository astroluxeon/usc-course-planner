package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.model.Plan;
import com.astroluxeon.usccourseplanner.model.User;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.PlanRepository;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import com.astroluxeon.usccourseplanner.repository.TagRepository;
import com.astroluxeon.usccourseplanner.service.catalog.ImportResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import tools.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;

import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Imports the generated per-term catalog the running app loads on startup.
 *
 * The importer aborts on the first entry it rejects, and real USC data has plenty
 * it might: zero-unit courses, multi-letter suffixes, "TBA" meeting times. Each of
 * those once took the application context down, so this test exists to catch a
 * regenerated file that no longer imports before anyone starts the app with it.
 */
// showSql is off because @DataJpaTest prints every statement by default, and for
// 4,000 courses that is about 40,000 lines burying everyone else's test output.
@DataJpaTest(showSql = false, properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
class GeneratedCatalogImportTest {

    @Autowired CourseRepository courses;
    @Autowired SectionRepository sections;
    @Autowired TagRepository tags;
    @Autowired PlanRepository plans;
    @Autowired EntityManager em;

    @Test
    void theGeneratedSpringCatalogImportsCleanly() throws Exception {
        CourseDataService service = new CourseDataService(courses, sections, tags, plans, new ObjectMapper());

        ImportResult result;
        try (InputStream in = getClass().getResourceAsStream("/catalog/catalog-spring-2027.json")) {
            assertThat(in).as("generated catalog on classpath").isNotNull();
            result = service.importCatalog(in);
        }

        assertThat(result.coursesCreated()).isGreaterThan(4000);
        assertThat(result.warnings()).isEmpty();
        // Suffixes survive: the lab-and-GE course a STARS row for PHYS 151 resolves to.
        assertThat(courses.findById("PHYS 151LG")).isPresent();
        assertThat(courses.findByCodeStartingWith("MUSC 200")).hasSize(1);
    }

    @Test
    void upgradesTheExistingSampleCatalogAndPlansThenReimportsWithoutChanges() throws Exception {
        CourseDataService service = new CourseDataService(courses, sections, tags, plans, new ObjectMapper());
        try (InputStream in = getClass().getResourceAsStream("/catalog/catalog.json")) {
            service.importCatalog(in);
        }
        em.flush();
        User student = new User("catalog-upgrade@usc.edu", "{noop}test");
        em.persist(student);
        Plan plan = new Plan(student.getId(), "Existing sample plan", Term.SPRING, 2027);
        plan.addSection(sections.findById(29905).orElseThrow());
        plans.saveAndFlush(plan);
        Long planId = plan.getId();
        em.clear();

        ImportResult result;
        try (InputStream in = getClass().getResourceAsStream("/catalog/catalog-spring-2027.json")) {
            result = service.importCatalog(in);
        }
        em.flush();
        em.clear();
        assertThat(result.sectionsRemoved()).isGreaterThanOrEqualTo(4);
        assertThat(sections.count()).isEqualTo(8223);
        assertThat(sections.findById(29905).orElseThrow().getCourse().getCode()).isEqualTo("CSCI 104L");
        assertThat(sections.findById(29901).orElseThrow().getCourse().getCode()).isEqualTo("CSCI 507");
        Plan saved = plans.findById(planId).orElseThrow();
        assertThat(saved.isNeedsReview()).isTrue();
        assertThat(saved.getSections()).isEmpty();
        Long meetingId = sections.findById(29905).orElseThrow().getMeetingTimes().getFirst().getId();

        ImportResult repeated;
        try (InputStream in = getClass().getResourceAsStream("/catalog/catalog-spring-2027.json")) {
            repeated = service.importCatalog(in);
        }
        em.flush();
        em.clear();
        assertThat(repeated.coursesCreated()).isZero();
        assertThat(repeated.sectionsRemoved()).isZero();
        assertThat(repeated.warnings()).isEmpty();
        assertThat(sections.findById(29905).orElseThrow().getMeetingTimes().getFirst().getId()).isEqualTo(meetingId);
    }
}
