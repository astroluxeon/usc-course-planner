package com.astroluxeon.usccourseplanner.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Exercise the local profile, real Flyway schema, catalog import, and shared security together. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:course_search_integration;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=validate",
        "catalog.load-on-startup=true"
})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class CourseSearchIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void guestsCanSearchTheMigratedCatalogWithoutDuplicateCoursesOrTerms() throws Exception {
        mvc.perform(get("/api/courses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[0].courseID").value("CSCI 103L"))
                .andExpect(jsonPath("$[0].courseName").value("Introduction to Programming"))
                .andExpect(jsonPath("$[0].units").value(4))
                .andExpect(jsonPath("$[0].offeredTerms", hasSize(1)))
                .andExpect(jsonPath("$[0].offeredTerms[0]").value("SPRING"))
                .andExpect(jsonPath("$[6].courseID").value("WRIT 150"));
    }

    @Test
    void normalizesAndCombinesKeywordDepartmentAndTerm() throws Exception {
        mvc.perform(get("/api/courses")
                        .param("query", "  PROGRAMMING  ")
                        .param("department", " csci ")
                        .param("term", " spring "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].courseID").value("CSCI 103L"));
    }

    @Test
    void matchesDescriptionsAndCourseCodes() throws Exception {
        mvc.perform(get("/api/courses").param("query", "algorithmic thinking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].courseID").value("CSCI 103L"));
        mvc.perform(get("/api/courses").param("query", "CSCI 104L"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].courseID").value("CSCI 104L"));
    }

    @Test
    void blankFiltersDoNotRestrictResults() throws Exception {
        mvc.perform(get("/api/courses").param("query", " ")
                        .param("department", " ").param("term", " "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)));
    }

    @Test
    void departmentIsAnExactMatchAndTermsComeFromSections() throws Exception {
        mvc.perform(get("/api/courses").param("department", "CS"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/courses").param("department", "CSCI").param("term", "SPRING"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(6)));
        mvc.perform(get("/api/courses").param("term", "FALL"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void nonexistentAndWildcardKeywordsReturnAnEmptyList() throws Exception {
        for (String keyword : new String[]{"nonexistent course", "%", "_"}) {
            mvc.perform(get("/api/courses").param("query", keyword))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(0)));
        }
    }

    @Test
    void invalidTermUsesTheSharedJsonErrorFormat() throws Exception {
        mvc.perform(get("/api/courses").param("term", "WINTER"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Term must be FALL, SPRING, or SUMMER"));
    }

    @Test
    void localProfileRetainsSharedSessionAuthentication() throws Exception {
        mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"));
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.error").value("Please log in to continue."));
    }
}
