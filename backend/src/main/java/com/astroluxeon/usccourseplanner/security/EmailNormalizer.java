package com.astroluxeon.usccourseplanner.security;

import java.util.Locale;

/** Emails are compared case-insensitively, so they are stored and looked up trimmed and lowercased. */
public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
