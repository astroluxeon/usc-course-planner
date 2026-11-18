package com.astroluxeon.usccourseplanner.planner;

import com.astroluxeon.usccourseplanner.model.enums.Term;
import java.util.ArrayList;
import java.util.List;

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

    /** Skips summer. */
    public static int nextRegular(int code) {
        int year = year(code);
        return switch (term(code)) {
            case SPRING, SUMMER -> year * 10 + 3;
            case FALL -> (year + 1) * 10 + 1;
        };
    }

    public static List<Integer> sequence(int startTerm, int count) {
        List<Integer> codes = new ArrayList<>();
        int code = startTerm;
        for (int i = 0; i < count; i++) {
            codes.add(code);
            code = nextRegular(code);
        }
        return codes;
    }
}
