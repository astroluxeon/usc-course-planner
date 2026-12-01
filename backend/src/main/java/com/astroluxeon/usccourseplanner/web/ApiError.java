package com.astroluxeon.usccourseplanner.web;

/**
 * The one error body every endpoint returns: {"error": "message"}.
 * The HTTP status code carries the error type (see docs/api-conventions.md).
 */
public record ApiError(String error) {

    public static ApiError of(String message) {
        return new ApiError(message);
    }
}
