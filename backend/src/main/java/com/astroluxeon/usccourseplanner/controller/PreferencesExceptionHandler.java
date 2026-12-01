package com.astroluxeon.usccourseplanner.controller;

import com.astroluxeon.usccourseplanner.exception.InvalidPreferencesException;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Error responses for preferences and plan checks, in the team's {"error": "..."} shape. */
@RestControllerAdvice(assignableTypes = {PreferencesController.class, PlanCheckController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PreferencesExceptionHandler {

    @ExceptionHandler(InvalidPreferencesException.class)
    public ResponseEntity<Map<String, String>> invalid(InvalidPreferencesException e) {
        return badRequest(e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> invalidBody(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse("Invalid request.");
        return badRequest(message);
    }

    /** Malformed JSON, an unknown day name, or a time not in "HH:mm" form. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> unreadable() {
        return badRequest("Request body must be valid JSON. Days are names like MONDAY and times look like 13:30.");
    }

    private static ResponseEntity<Map<String, String>> badRequest(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", message));
    }
}
