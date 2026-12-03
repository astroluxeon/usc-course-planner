package com.astroluxeon.usccourseplanner.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.astroluxeon.usccourseplanner.dto.preferences.NormalizedPreferences;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import com.astroluxeon.usccourseplanner.security.AuthenticatedUser;
import com.astroluxeon.usccourseplanner.service.CurrentUserService;
import com.astroluxeon.usccourseplanner.service.PlanCatalogResolver;
import com.astroluxeon.usccourseplanner.service.PlanCheckService;
import com.astroluxeon.usccourseplanner.service.PreferencesService;
import java.time.DayOfWeek;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * HTTP contract of POST /api/plans/check, using the real PlanCheckService and catalog lookup with
 * mocked repositories. PlanCatalogResolverTest covers the lookup against the real catalog.
 */
@WebMvcTest(PlanCheckController.class)
@Import({PlanCheckService.class, PlanCatalogResolver.class, CurrentUserService.class})
class PlanCheckControllerTest {

    @MockitoBean
    private com.astroluxeon.usccourseplanner.service.PlanSectionCheckService sectionChecks;

    @MockitoBean
    private com.astroluxeon.usccourseplanner.service.PublishedTermService terms;

    @MockitoBean
    private com.astroluxeon.usccourseplanner.service.PlanAcademicCheckService academicChecks;

    private static final UUID USER_ID = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final AuthenticatedUser STUDENT = new AuthenticatedUser(USER_ID, "trojan@usc.edu", null);

    /** CSCI 201 MWF 11:00-11:50 and MATH 225 MW 11:00-12:20: the testing plan's conflict case. */
    private static final String CONFLICTING_PLAN = """
            {
              "courses": [
                {"courseId": "CSCI 201", "name": "Principles of Software Development", "units": 4,
                 "sections": [{"sectionId": "29930", "type": "LECTURE",
                   "meetings": [{"days": ["MONDAY", "WEDNESDAY", "FRIDAY"], "start": "11:00", "end": "11:50"}]}]},
                {"courseId": "MATH 225", "units": 4,
                 "sections": [{"sectionId": "40211",
                   "meetings": [{"days": ["MONDAY", "WEDNESDAY"], "start": "11:00", "end": "12:20"}]}]}
              ]%s
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PreferencesService preferencesService;

    @MockitoBean
    private CourseRepository courseRepository;

    @MockitoBean
    private SectionRepository sectionRepository;

    private static MockHttpServletRequestBuilder check(String body) {
        return post("/api/plans/check").with(user(STUDENT)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    @Test
    void reportsTheConflictWithEverythingTheCalendarNeeds() throws Exception {
        given(preferencesService.effectivePreferences(USER_ID)).willReturn(NormalizedPreferences.NONE);

        mvc.perform(check(CONFLICTING_PLAN.formatted("")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.totalUnits").value(8.0))
                .andExpect(jsonPath("$.minUnits").value(12.0))
                .andExpect(jsonPath("$.maxUnits").value(18.0))
                .andExpect(jsonPath("$.issues[0].severity").value("ERROR"))
                .andExpect(jsonPath("$.issues[0].kind").value("TIME_CONFLICT"))
                .andExpect(jsonPath("$.issues[0].courseIds[0]").value("CSCI 201"))
                .andExpect(jsonPath("$.issues[0].courseIds[1]").value("MATH 225"))
                .andExpect(jsonPath("$.issues[0].sectionIds[1]").value("40211"))
                .andExpect(jsonPath("$.issues[0].days[0]").value("MONDAY"))
                .andExpect(jsonPath("$.issues[0].days[1]").value("WEDNESDAY"))
                .andExpect(jsonPath("$.issues[0].start").value("11:00"))
                .andExpect(jsonPath("$.issues[0].end").value("11:50"))
                .andExpect(jsonPath("$.issues[1].kind").value("BELOW_MIN_UNITS"));
    }

    @Test
    void usesSavedPreferencesWhenTheBodyHasNone() throws Exception {
        given(preferencesService.effectivePreferences(USER_ID)).willReturn(new NormalizedPreferences(
                null, null, List.of(DayOfWeek.FRIDAY), List.of(), null, null, List.of(), List.of()));

        mvc.perform(check(CONFLICTING_PLAN.formatted("")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issues[?(@.kind == 'DAY_OFF')].courseIds[0]").value("CSCI 201"));
    }

    @Test
    void preferencesInTheBodyAreUsedInsteadOfSavedOnes() throws Exception {
        String body = CONFLICTING_PLAN.formatted(", \"preferences\": {\"minUnits\": 8, \"maxUnits\": 8}");

        mvc.perform(check(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minUnits").value(8.0))
                .andExpect(jsonPath("$.issues[?(@.kind == 'BELOW_MIN_UNITS')]").isEmpty());
        verifyNoInteractions(preferencesService);
    }

    @Test
    void invalidPreferencesInTheBodyAreA400() throws Exception {
        String body = CONFLICTING_PLAN.formatted(", \"preferences\": {\"minUnits\": 30}");

        mvc.perform(check(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Minimum units can't be above 22."));
    }

    @Test
    void missingCoursesIsA400() throws Exception {
        mvc.perform(check("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("courses is required."));
    }

    @Test
    void courseWithoutIdIsA400() throws Exception {
        mvc.perform(check("{\"courses\": [{\"units\": 4}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Each course needs a courseId."));
    }

    @Test
    void meetingThatEndsBeforeItStartsIsA400() throws Exception {
        String body = """
                {"courses": [{"courseId": "CSCI 201", "units": 4, "sections": [{"sectionId": "1",
                  "meetings": [{"days": ["MONDAY"], "start": "12:00", "end": "11:00"}]}]}],
                 "preferences": {}}
                """;
        mvc.perform(check(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Section 1 of CSCI 201 has a meeting that ends before it starts."));
    }

    @Test
    void returnsTheCoursesItChecked() throws Exception {
        given(preferencesService.effectivePreferences(USER_ID)).willReturn(NormalizedPreferences.NONE);

        mvc.perform(check(CONFLICTING_PLAN.formatted("")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courses[0].courseId").value("CSCI 201"))
                .andExpect(jsonPath("$.courses[0].name").value("Principles of Software Development"))
                .andExpect(jsonPath("$.courses[1].sections[0].meetings[0].start").value("11:00"));
    }

    @Test
    void sectionMissingFromTheCatalogIsA400() throws Exception {
        given(sectionRepository.findAllById(List.of(99999))).willReturn(List.of());
        String body = """
                {"courses": [{"courseId": "CSCI 201", "units": 4, "sections": [{"sectionId": "99999"}]}],
                 "preferences": {}}
                """;

        mvc.perform(check(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(
                        "Section 99999 isn't in the course catalog. Include its meetings or pick another section."));
    }

    @Test
    void courseMissingFromTheCatalogWithoutUnitsIsA400() throws Exception {
        given(courseRepository.findByCodeIgnoreCase("ZZZ 101")).willReturn(Optional.empty());

        mvc.perform(check("{\"courses\": [{\"courseId\": \"ZZZ 101\"}], \"preferences\": {}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(
                        "ZZZ 101 isn't in the course catalog, so its units must be included."));
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(post("/api/plans/check").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CONFLICTING_PLAN.formatted("")))
                .andExpect(status().isUnauthorized());
    }
}
