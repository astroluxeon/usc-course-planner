package com.astroluxeon.usccourseplanner.planner;

import com.astroluxeon.usccourseplanner.model.enums.Term;

/** USC term codes: YYYYT, T = 1 spring, 2 summer, 3 fall. */
public final class TermCode {

    private TermCode() {
    }

    public static Term term(int code) {
        if (code < 10000 || code > 99999) {
            throw new IllegalArgumentException("Invalid USC term code: " + code);
        }
        return switch (code % 10) {
            case 1 -> Term.SPRING;
            case 2 -> Term.SUMMER;
            case 3 -> Term.FALL;
            default -> throw new IllegalArgumentException("Invalid USC term code: " + code);
        };
    }

    public static int year(int code) {
        return code / 10;
    }

}
