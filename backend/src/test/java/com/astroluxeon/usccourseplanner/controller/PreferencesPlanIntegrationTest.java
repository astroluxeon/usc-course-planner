package com.astroluxeon.usccourseplanner.controller;

import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real session/CSRF security, Flyway schema, services, repositories, and startup catalog together. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:preferences_plan_integration;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=validate",
        "catalog.load-on-startup=true"
})
@AutoConfigureMockMvc
class PreferencesPlanIntegrationTest {

    @Autowired
    private MockMvc mvc;

    private record Client(MockHttpSession session, Cookie csrf) {
        MockHttpServletRequestBuilder request(MockHttpServletRequestBuilder request) {
            return request.session(session).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue());
        }
    }

    private static Cookie csrfCookie(MvcResult result) {
        Cookie found = null;
        for (Cookie cookie : result.getResponse().getCookies()) {
            if (cookie.getName().equals("XSRF-TOKEN")) found = cookie;
        }
        assertThat(found).isNotNull();
        return found;
    }

    private Client register() throws Exception {
        Cookie csrf = csrfCookie(mvc.perform(get("/api/auth/csrf")).andReturn());
        MvcResult result = mvc.perform(post("/api/auth/register").cookie(csrf)
                        .header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + UUID.randomUUID() + "@usc.edu\",\"password\":\"Fight-on-123!\"}"))
                .andExpect(status().isCreated()).andReturn();
        return new Client((MockHttpSession) result.getRequest().getSession(false), csrfCookie(result));
    }

    @Test
    void savesReloadsAndResetsPreferencesWithoutChangingAnotherAccount() throws Exception {
        Client alice = register();
        Client bob = register();
        String body = """
                {"minUnits":12,"maxUnits":18,"preferredStartTime":"09:00","preferredEndTime":"17:00",
                 "daysOff":["FRIDAY"],"preferredCourses":["csci-310"],
                 "unavailableTimes":[{"day":"TUESDAY","start":"08:00","end":"11:00"}]}
                """;
        mvc.perform(alice.request(put("/api/preferences")).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saved").value(true));
        mvc.perform(alice.request(get("/api/preferences")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredStartTime").value("09:00"))
                .andExpect(jsonPath("$.preferredEndTime").value("17:00"))
                .andExpect(jsonPath("$.unavailableTimes[0].start").value("08:00"))
                .andExpect(jsonPath("$.preferredCourses[0]").value("CSCI 310"));
        mvc.perform(bob.request(get("/api/preferences")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saved").value(false));
        mvc.perform(alice.request(delete("/api/preferences"))).andExpect(status().isNoContent());
        mvc.perform(alice.request(get("/api/preferences")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saved").value(false));
    }

    @Test
    void resolvesCatalogMeetingTimesAndAppliesSavedPreferences() throws Exception {
        Client client = register();
        mvc.perform(client.request(put("/api/preferences")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"daysOff\":[\"TUESDAY\"],\"excludedCourses\":[\"CSCI 104L\"]}"))
                .andExpect(status().isOk());
        mvc.perform(client.request(post("/api/plans/check")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courses\":[{\"courseId\":\"CSCI 104L\",\"sections\":[{\"sectionId\":\"29910\"}]}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUnits").value(4))
                .andExpect(jsonPath("$.courses[0].sections[0].meetings[0].start").value("12:30"))
                .andExpect(jsonPath("$.issues[?(@.kind == 'DAY_OFF')]").isNotEmpty())
                .andExpect(jsonPath("$.issues[?(@.kind == 'EXCLUDED_COURSE')]").isNotEmpty());
    }

    @Test
    void rejectsNullMeetingDaysAndPreservesTheFeatureValidationMessages() throws Exception {
        Client client = register();
        mvc.perform(client.request(post("/api/plans/check")).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"courses":[{"courseId":"CSCI 201","units":4,"sections":[{"sectionId":"29930",
                                  "meetings":[{"days":[null],"start":"09:00","end":"10:00"}]}]}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Meeting days can't contain an empty day."));
        mvc.perform(client.request(post("/api/plans/check")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("courses is required."));
        mvc.perform(client.request(put("/api/preferences")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minUnits\":4}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Minimum units can't be below 8."));
    }

    @Test
    void requiresSessionAndCsrfForTheProtectedApi() throws Exception {
        mvc.perform(get("/api/preferences")).andExpect(status().isUnauthorized());
        Cookie csrf = csrfCookie(mvc.perform(get("/api/auth/csrf")).andReturn());
        mvc.perform(post("/api/plans/check").cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"courses\":[]}"))
                .andExpect(status().isUnauthorized());
        Client client = register();
        mvc.perform(put("/api/preferences").session(client.session())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }
}
