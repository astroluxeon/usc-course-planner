package com.astroluxeon.usccourseplanner.planner;

public record PlanOptions(int startTerm, int numTerms) {

    public static final int MAX_TERMS = 12;

    public PlanOptions {
        TermCode.term(startTerm); // validates the code
        if (numTerms < 1 || numTerms > MAX_TERMS) {
            throw new IllegalArgumentException("numTerms must be between 1 and " + MAX_TERMS);
        }
    }
}
