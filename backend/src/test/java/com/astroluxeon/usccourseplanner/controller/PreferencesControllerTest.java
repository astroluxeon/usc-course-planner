package com.astroluxeon.usccourseplanner.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.astroluxeon.usccourseplanner.dto.preferences.NormalizedPreferences;
import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesRequest;
import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesResponse;
import com.astroluxeon.usccourseplanner.dto.preferences.TimeRangeDto;
import com.astroluxeon.usccourseplanner.exception.InvalidPreferencesException;
import com.astroluxeon.usccourseplanner.security.AuthenticatedUser;
import com.astroluxeon.usccourseplanner.service.CurrentUserService;
import com.astroluxeon.usccourseplanner.service.PreferencesService;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * HTTP contract of /api/preferences. Runs with Spring Boot's default security (every request
 * must be signed in, CSRF on), which matches the rules in the auth PR's SecurityConfig.
 */
@WebMvcTest(PreferencesController.class)
@Import(CurrentUserService.class)
class PreferencesControllerTest {

    private static final UUID USER_ID = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final AuthenticatedUser STUDENT = new AuthenticatedUser(USER_ID, "trojan@usc.edu", null);

    private static final String VALID_BODY = """
            {
              "minUnits": 12,
              "maxUnits": 18,
              "daysOff": ["FRIDAY"],
              "unavailableTimes": [{"day": "TUESDAY", "start": "08:00", "end": "11:00"}],
              "preferredStartTime": "09:00",
              "preferredEndTime": "17:00",
              "preferredCourses": ["CSCI 310"],
              "excludedCourses": ["EE 450"]
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PreferencesService preferencesService;

    private static MockHttpServletRequestBuilder asStudent(MockHttpServletRequestBuilder request) {
        return request.with(user(STUDENT)).with(csrf());
    }

    private static PreferencesResponse savedResponse() {
        NormalizedPreferences p = new NormalizedPreferences(12.0, 18.0, List.of(DayOfWeek.FRIDAY),
                List.of(new TimeRangeDto(DayOfWeek.TUESDAY, LocalTime.of(8, 0), LocalTime.of(11, 0))),
                LocalTime.of(9, 0), LocalTime.of(17, 0), List.of("CSCI 310"), List.of("EE 450"));
        return PreferencesResponse.from(p, Instant.parse("2026-11-27T20:00:00Z"));
    }

    @Test
    void getRequiresLogin() throws Exception {
        mvc.perform(get("/api/preferences")).andExpect(status().isUnauthorized());
        verifyNoInteractions(preferencesService);
    }

    @Test
    void getReturnsTheSignedInStudentsPreferences() throws Exception {
        given(preferencesService.getPreferences(USER_ID)).willReturn(savedResponse());

        mvc.perform(get("/api/preferences").with(user(STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minUnits").value(12.0))
                .andExpect(jsonPath("$.maxUnits").value(18.0))
                .andExpect(jsonPath("$.daysOff[0]").value("FRIDAY"))
                .andExpect(jsonPath("$.unavailableTimes[0].day").value("TUESDAY"))
                .andExpect(jsonPath("$.unavailableTimes[0].start").value("08:00"))
                .andExpect(jsonPath("$.unavailableTimes[0].end").value("11:00"))
                .andExpect(jsonPath("$.preferredStartTime").value("09:00"))
                .andExpect(jsonPath("$.preferredEndTime").value("17:00"))
                .andExpect(jsonPath("$.preferredCourses[0]").value("CSCI 310"))
                .andExpect(jsonPath("$.excludedCourses[0]").value("EE 450"))
                .andExpect(jsonPath("$.saved").value(true));
    }

    @Test
    void getWithNothingSavedReturnsEmptyPreferences() throws Exception {
        given(preferencesService.getPreferences(USER_ID))
                .willReturn(PreferencesResponse.from(NormalizedPreferences.NONE, null));

        mvc.perform(get("/api/preferences").with(user(STUDENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(false))
                .andExpect(jsonPath("$.minUnits").doesNotExist())
                .andExpect(jsonPath("$.daysOff").isEmpty())
                .andExpect(jsonPath("$.unavailableTimes").isEmpty());
    }

    @Test
    void putSavesForTheSignedInStudentOnly() throws Exception {
        given(preferencesService.savePreferences(eq(USER_ID), any())).willReturn(savedResponse());

        mvc.perform(asStudent(put("/api/preferences"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(true))
                .andExpect(jsonPath("$.updatedAt").value("2026-11-27T20:00:00Z"));

        ArgumentCaptor<PreferencesRequest> body = ArgumentCaptor.forClass(PreferencesRequest.class);
        verify(preferencesService).savePreferences(eq(USER_ID), body.capture());
        PreferencesRequest sent = body.getValue();
        assertThat(sent.minUnits()).isEqualTo(12.0);
        assertThat(sent.daysOff()).containsExactly(DayOfWeek.FRIDAY);
        assertThat(sent.unavailableTimes()).containsExactly(
                new TimeRangeDto(DayOfWeek.TUESDAY, LocalTime.of(8, 0), LocalTime.of(11, 0)));
        assertThat(sent.preferredStartTime()).isEqualTo(LocalTime.of(9, 0));
        assertThat(sent.excludedCourses()).containsExactly("EE 450");
    }

    @Test
    void putIgnoresAUserIdInTheBody() throws Exception {
        given(preferencesService.savePreferences(eq(USER_ID), any())).willReturn(savedResponse());

        mvc.perform(asStudent(put("/api/preferences"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\": \"99999999-9999-9999-9999-999999999999\", \"minUnits\": 12}"))
                .andExpect(status().isOk());

        verify(preferencesService).savePreferences(eq(USER_ID), any());
    }

    @Test
    void putRequiresLogin() throws Exception {
        mvc.perform(put("/api/preferences").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(preferencesService);
    }

    @Test
    void putRequiresCsrfToken() throws Exception {
        mvc.perform(put("/api/preferences").with(user(STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(preferencesService);
    }

    @Test
    void ruleViolationIsA400WithTheMessage() throws Exception {
        given(preferencesService.savePreferences(eq(USER_ID), any()))
                .willThrow(new InvalidPreferencesException("Minimum units can't be below 8."));

        mvc.perform(asStudent(put("/api/preferences"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minUnits\": 4}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Minimum units can't be below 8."));
    }

    @Test
    void malformedJsonIsA400() throws Exception {
        mvc.perform(asStudent(put("/api/preferences"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minUnits\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(preferencesService);
    }

    @Test
    void unknownDayIsA400() throws Exception {
        mvc.perform(asStudent(put("/api/preferences"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"daysOff\": [\"FUNDAY\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(preferencesService);
    }

    @Test
    void timeNotInHourMinuteFormIsA400() throws Exception {
        mvc.perform(asStudent(put("/api/preferences"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferredStartTime\": \"9am\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(preferencesService);
    }

    @Test
    void deleteResetsAndReturns204() throws Exception {
        mvc.perform(asStudent(delete("/api/preferences")))
                .andExpect(status().isNoContent());
        verify(preferencesService).resetPreferences(USER_ID);
    }

    @Test
    void deleteRequiresLogin() throws Exception {
        mvc.perform(delete("/api/preferences").with(csrf()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(preferencesService);
    }
}
