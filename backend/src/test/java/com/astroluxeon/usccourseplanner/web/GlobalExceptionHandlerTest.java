package com.astroluxeon.usccourseplanner.web;

import com.astroluxeon.usccourseplanner.model.enums.Term;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Testing Plan: "Send valid and invalid API requests based on shared conventions".
 * Checks that each kind of failure gets the status code and {"error": "..."} body
 * from docs/api-conventions.md.
 */
class GlobalExceptionHandlerTest {

    final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @SuppressWarnings("unused")
    void search(Term term, Object body) {}

    private MethodParameter param(int index) throws NoSuchMethodException {
        return new MethodParameter(getClass().getDeclaredMethod("search", Term.class, Object.class), index);
    }

    @Test
    void unknownEnumQueryParameterIs400WithAllowedValues() throws Exception {
        var ex = new MethodArgumentTypeMismatchException("WINTER", Term.class, "term", param(0),
                new IllegalArgumentException("No enum constant"));

        assertError(handler.handleTypeMismatch(ex), 400, "term must be one of FALL, SPRING, SUMMER");
    }

    @Test
    void invalidRequestBodyListsEachFieldSorted() throws Exception {
        var binding = new BeanPropertyBindingResult(new Object(), "request");
        binding.addError(new FieldError("request", "password", "size must be between 8 and 72"));
        binding.addError(new FieldError("request", "email", "must not be blank"));
        var ex = new MethodArgumentNotValidException(param(1), binding);

        assertError(handler.handleInvalidBody(ex), 400,
                "email: must not be blank; password: size must be between 8 and 72");
    }

    @Test
    void malformedJsonIs400() {
        var ex = new HttpMessageNotReadableException("JSON parse error", new MockHttpInputMessage(new byte[0]));
        assertError(handler.handleUnreadableBody(ex), 400, "Request body is missing or is not valid JSON");
    }

    @Test
    void missingParameterIs400() {
        assertError(handler.handleMissingParameter(new MissingServletRequestParameterException("term", "Term")),
                400, "term is required");
    }

    @Test
    void domainValidationIs400WithItsMessage() {
        assertError(handler.handleIllegalArgument(new IllegalArgumentException("minUnits must be between 8 and 22, got 7")),
                400, "minUnits must be between 8 and 22, got 7");
    }

    @Test
    void responseStatusExceptionKeepsStatusAndReason() {
        assertError(handler.handleResponseStatus(new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found")),
                404, "Plan not found");
        assertError(handler.handleResponseStatus(new ResponseStatusException(HttpStatus.FORBIDDEN)),
                403, "Forbidden");
        assertError(handler.handleResponseStatus(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.")),
                401, "Invalid email or password.");
    }

    @Test
    void databaseConstraintViolationIs409WithoutSqlDetails() {
        var ex = new DataIntegrityViolationException("Duplicate entry 'a@usc.edu' for key 'users.uq_users_email'");
        ResponseEntity<ApiError> response = handler.handleDataIntegrity(ex);
        assertError(response, 409, "Request conflicts with existing data");
        assertThat(response.getBody().error()).doesNotContain("uq_users_email");
    }

    @Test
    void unexpectedExceptionIs500WithoutDetails() {
        ResponseEntity<ApiError> response = handler.handleUnexpected(new NullPointerException("secret internal detail"));
        assertError(response, 500, "Something went wrong on the server");
    }

    @Test
    void oversizedUploadIs413() {
        assertError(handler.handleUploadTooLarge(new MaxUploadSizeExceededException(10 * 1024 * 1024)),
                413, "File is too large");
    }

    @Test
    void springClientErrorsKeepTheirStatus() {
        var ex = new HttpMediaTypeNotSupportedException(MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON));
        assertError(handler.handleUnexpected(ex), 415, "Unsupported Media Type");
    }

    @Test
    void securityExceptionsAreLeftToSpringSecurity() {
        assertThatThrownBy(() -> handler.rethrowSecurityException(new AccessDeniedException("nope")))
                .isInstanceOf(AccessDeniedException.class);
    }

    private static void assertError(ResponseEntity<ApiError> response, int status, String message) {
        assertThat(response.getStatusCode().value()).isEqualTo(status);
        assertThat(response.getBody()).isEqualTo(new ApiError(message));
    }
}
