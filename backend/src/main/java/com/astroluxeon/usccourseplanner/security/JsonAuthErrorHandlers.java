package com.astroluxeon.usccourseplanner.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/** Returns 401/403 as {"error": "..."} JSON instead of redirecting to a login page. */
public final class JsonAuthErrorHandlers {

    private JsonAuthErrorHandlers() {
    }

    public static AuthenticationEntryPoint unauthorized() {
        return (request, response, ex) ->
                write(response, HttpStatus.UNAUTHORIZED, "Please log in to continue.");
    }

    public static AccessDeniedHandler forbidden() {
        return (request, response, ex) ->
                write(response, HttpStatus.FORBIDDEN, "You do not have access to this resource.");
    }

    private static void write(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        // Messages are fixed strings without quotes or backslashes, so no JSON escaping is needed.
        response.getWriter().write("{\"error\":\"" + message + "\"}");
    }
}
