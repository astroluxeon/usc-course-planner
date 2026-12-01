package com.astroluxeon.usccourseplanner.controller;

import com.astroluxeon.usccourseplanner.dto.auth.LoginRequest;
import com.astroluxeon.usccourseplanner.dto.auth.RegisterRequest;
import com.astroluxeon.usccourseplanner.dto.auth.UserResponse;
import com.astroluxeon.usccourseplanner.security.AuthenticatedUser;
import com.astroluxeon.usccourseplanner.security.SessionLogin;
import com.astroluxeon.usccourseplanner.service.AuthService;
import com.astroluxeon.usccourseplanner.service.CurrentUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Account registration, login and the current-user check. Logout is POST /api/auth/logout,
 * handled by Spring Security's logout filter (see SecurityConfig).
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final SessionLogin sessionLogin;
    private final CurrentUserService currentUserService;

    public AuthController(AuthService authService, SessionLogin sessionLogin, CurrentUserService currentUserService) {
        this.authService = authService;
        this.sessionLogin = sessionLogin;
        this.currentUserService = currentUserService;
    }

    /** Creates the account and logs it in. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest body,
                                 HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = authService.register(body);
        sessionLogin.establish(authentication, request, response);
        return UserResponse.from((AuthenticatedUser) authentication.getPrincipal());
    }

    @PostMapping("/login")
    public UserResponse login(@Valid @RequestBody LoginRequest body,
                              HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = authService.login(body);
        sessionLogin.establish(authentication, request, response);
        return UserResponse.from((AuthenticatedUser) authentication.getPrincipal());
    }

    /** The logged-in account, or 401. The frontend calls this on page load to restore the session. */
    @GetMapping("/me")
    public UserResponse me() {
        return UserResponse.from(currentUserService.requireUser());
    }

    /**
     * Sets the raw XSRF-TOKEN cookie and returns a masked token in the response body.
     * The SPA must copy the cookie value into X-XSRF-TOKEN, not the masked body token.
     * Call once before the first POST if the frontend has not made any other request yet.
     */
    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }
}
