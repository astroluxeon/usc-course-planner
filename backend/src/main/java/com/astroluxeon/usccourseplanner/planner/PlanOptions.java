package com.astroluxeon.usccourseplanner.planner;

public record PlanOptions(int startTerm, int numTerms) {

    public static final int MAX_TERMS = 1;

    public PlanOptions {
        TermCode.term(startTerm); // validates the code
        if (numTerms < 1 || numTerms > MAX_TERMS) {
            throw new IllegalArgumentException("Only one published semester can be generated at a time.");
        }
    }
}
