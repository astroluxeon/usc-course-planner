package com.astroluxeon.usccourseplanner.parser;

/**
 * Thrown when a STARS upload can't be turned into a report at all, e.g. the file
 * isn't a PDF, is password protected, or has none of the markers a STARS report has.
 *
 * Problems with individual rows are not errors: they become warnings on
 * {@link StarsReport#warnings()} so the student still sees the rest of their record.
 */
public class StarsParseException extends RuntimeException {

    public StarsParseException(String message) {
        super(message);
    }

    public StarsParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
