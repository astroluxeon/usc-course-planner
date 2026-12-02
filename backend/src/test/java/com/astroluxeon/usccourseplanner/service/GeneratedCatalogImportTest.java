package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import com.astroluxeon.usccourseplanner.repository.TagRepository;
import com.astroluxeon.usccourseplanner.service.catalog.ImportResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import tools.jackson.databind.ObjectMapper;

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

    @Test
    void theGeneratedSpringCatalogImportsCleanly() throws Exception {
        CourseDataService service = new CourseDataService(courses, sections, tags, new ObjectMapper());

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
}
