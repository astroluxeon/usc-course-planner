package com.astroluxeon.usccourseplanner.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.astroluxeon.usccourseplanner.planner.SamplePlanningInputSource;
import com.astroluxeon.usccourseplanner.security.AuthenticatedUser;
import com.astroluxeon.usccourseplanner.service.CurrentUserService;
import com.astroluxeon.usccourseplanner.service.DatabasePlanningInputSource;
import com.astroluxeon.usccourseplanner.service.PlanService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PlanController.class)
@Import({PlanService.class, CurrentUserService.class})
class PlanControllerTest {

    @MockitoBean
    private com.astroluxeon.usccourseplanner.service.PublishedTermService terms;

    private static final UUID USER_ID = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final AuthenticatedUser STUDENT = new AuthenticatedUser(USER_ID, "trojan@usc.edu", null);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DatabasePlanningInputSource inputSource;

    private org.springframework.test.web.servlet.ResultActions generate(String body, boolean loggedIn) throws Exception {
        var request = post("/api/plans/generate").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(loggedIn ? request.with(user(STUDENT)) : request);
    }

    @Test
    void requiresLogin() throws Exception {
        generate("{\"startTerm\": 20271}", false).andExpect(status().isUnauthorized());
    }

    @Test
    void plansForTheLoggedInUser() throws Exception {
        given(inputSource.load(USER_ID)).willReturn(new SamplePlanningInputSource().load(USER_ID));

        generate("{\"startTerm\": 20271}", true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.terms[0].termCode").value(20271))
                .andExpect(jsonPath("$.terms[0].courses").isNotEmpty());
    }

    @Test
    void missingStarsRecordIsA400() throws Exception {
        given(inputSource.load(USER_ID)).willThrow(
                new IllegalArgumentException("Upload your STARS report before generating a plan."));

        generate("{\"startTerm\": 20271}", true)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Upload your STARS report before generating a plan."));
    }

    @Test
    void missingStartTermIsA400() throws Exception {
        generate("{}", true).andExpect(status().isBadRequest());
    }
}
