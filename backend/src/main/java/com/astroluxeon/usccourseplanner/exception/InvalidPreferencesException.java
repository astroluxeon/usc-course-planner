package com.astroluxeon.usccourseplanner.exception;

/** Preferences or plan input that breaks a rule; the message is shown to the student (HTTP 400). */
public class InvalidPreferencesException extends RuntimeException {
    public InvalidPreferencesException(String message) {
        super(message);
    }
}
