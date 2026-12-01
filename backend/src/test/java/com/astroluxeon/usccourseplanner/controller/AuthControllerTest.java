package com.astroluxeon.usccourseplanner.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.astroluxeon.usccourseplanner.config.SecurityConfig;
import com.astroluxeon.usccourseplanner.config.WebConfig;
import com.astroluxeon.usccourseplanner.web.GlobalExceptionHandler;
import com.astroluxeon.usccourseplanner.dto.auth.LoginRequest;
import com.astroluxeon.usccourseplanner.dto.auth.RegisterRequest;
import com.astroluxeon.usccourseplanner.exception.EmailAlreadyRegisteredException;
import com.astroluxeon.usccourseplanner.security.AuthenticatedUser;
import com.astroluxeon.usccourseplanner.security.DatabaseUserDetailsService;
import com.astroluxeon.usccourseplanner.security.SessionLogin;
import com.astroluxeon.usccourseplanner.service.AuthService;
import com.astroluxeon.usccourseplanner.service.CurrentUserService;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, WebConfig.class, SessionLogin.class, CurrentUserService.class,
        AuthExceptionHandler.class, GlobalExceptionHandler.class})
class AuthControllerTest {

    private static final UUID USER_ID = UUID.fromString("11111111-2222-3333-4444-555555555555");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private DatabaseUserDetailsService userDetailsService;

    @Test
    void configuredFrontendCanPreflightLoginWithoutAuthentication() throws Exception {
        mvc.perform(options("/api/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,x-xsrf-token"))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    assertThat(result.getResponse().getHeader("Access-Control-Allow-Origin"))
                            .isEqualTo("http://localhost:5173");
                    assertThat(result.getResponse().getHeader("Access-Control-Allow-Credentials"))
                            .isEqualTo("true");
                });
    }

    @Test
    void unconfiguredOriginCannotUseCredentialedApi() throws Exception {
        mvc.perform(options("/api/auth/login")
                        .header("Origin", "https://untrusted.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    private static Authentication signedIn() {
        AuthenticatedUser user = new AuthenticatedUser(USER_ID, "trojan@usc.edu", null);
        return UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
    }

    /** The last Set-Cookie wins in a browser; a rotation first clears the cookie, then sets the new one. */
    private static Cookie lastCookie(MvcResult result, String name) {
        Cookie found = null;
        for (Cookie cookie : result.getResponse().getCookies()) {
            if (cookie.getName().equals(name)) {
                found = cookie;
            }
        }
        return found;
    }

    /** What the React app does: fetch the XSRF-TOKEN cookie, then echo it in the X-XSRF-TOKEN header. */
    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie xsrf = lastCookie(mvc.perform(get("/api/auth/csrf")).andReturn(), "XSRF-TOKEN");
        return withCsrf(request, xsrf);
    }

    private static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request, Cookie xsrf) {
        return request.cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
    }

    @Test
    void registerCreatesAccountAndLogsIn() throws Exception {
        given(authService.register(any(RegisterRequest.class))).willReturn(signedIn());

        MvcResult result = mvc.perform(withCsrf(post("/api/auth/register"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"trojan@usc.edu\",\"password\":\"fight-on-123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(USER_ID.toString()))
                .andExpect(jsonPath("$.email").value("trojan@usc.edu"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(USER_ID.toString()));
    }

    @Test
    void registerRejectsInvalidInput() throws Exception {
        mvc.perform(withCsrf(post("/api/auth/register"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"fight-on-123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Enter a valid email address."));

        mvc.perform(withCsrf(post("/api/auth/register"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"trojan@usc.edu\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Password must be 8 to 72 characters."));
    }

    @Test
    void registerWithTakenEmailIsConflict() throws Exception {
        given(authService.register(any(RegisterRequest.class))).willThrow(new EmailAlreadyRegisteredException());

        mvc.perform(withCsrf(post("/api/auth/register"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"trojan@usc.edu\",\"password\":\"fight-on-123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("An account with that email already exists."));
    }

    @Test
    void loginWithWrongPasswordIsUnauthorized() throws Exception {
        given(authService.login(any(LoginRequest.class))).willThrow(new BadCredentialsException("bad"));

        mvc.perform(withCsrf(post("/api/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"trojan@usc.edu\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Invalid email or password."));
    }

    @Test
    void postWithoutCsrfTokenIsForbidden() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"trojan@usc.edu\",\"password\":\"fight-on-123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").exists());
    }

    /** The flow the React app uses: read the XSRF-TOKEN cookie, send it back as X-XSRF-TOKEN. */
    @Test
    void browserCsrfFlowWorks() throws Exception {
        given(authService.login(any(LoginRequest.class))).willReturn(signedIn());

        MvcResult csrfResult = mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrf = lastCookie(csrfResult, "XSRF-TOKEN");
        assertThat(xsrf).isNotNull();

        MvcResult login = mvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"trojan@usc.edu\",\"password\":\"fight-on-123\"}"))
                .andExpect(status().isOk())
                .andReturn();

        // The token is rotated on login; the browser replaces its cookie with the new value.
        Cookie rotated = lastCookie(login, "XSRF-TOKEN");
        assertThat(rotated).isNotNull();
        assertThat(rotated.getValue()).isNotEmpty().isNotEqualTo(xsrf.getValue());
    }

    @Test
    void meWithoutLoginIsUnauthorized() throws Exception {
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Please log in to continue."));
    }

    @Test
    void otherApiRoutesRequireLogin() throws Exception {
        mvc.perform(get("/api/preferences"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Please log in to continue."));
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        given(authService.login(any(LoginRequest.class))).willReturn(signedIn());

        MvcResult login = mvc.perform(withCsrf(post("/api/auth/login"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"trojan@usc.edu\",\"password\":\"fight-on-123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mvc.perform(withCsrf(post("/api/auth/logout"), lastCookie(login, "XSRF-TOKEN")).session(session))
                .andExpect(status().isNoContent());

        assertThat(session.isInvalid()).isTrue();
    }
}
