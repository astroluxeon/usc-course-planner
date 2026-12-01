package com.astroluxeon.usccourseplanner.parser;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.Term;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Everything we read out of one STARS report. This is also the JSON the frontend
 * gets back from POST /api/academic-record/stars, so the field names here are the
 * field names in {@code frontend/src/types/AcademicRecord.ts}.
 *
 * Note on the student's USC ID: STARS prints it next to the name. We deliberately
 * don't extract it. The planner never needs it, and not reading it means it can't
 * leak into logs, the JSON response, or the database.
 */
public record StarsReport(
        Student student,
        Units units,
        List<Course> courses,
        List<Requirement> requirements,
        List<String> warnings) {

    /** Header fields from the "PERTINENT DATA SECTION" at the top of the report. */
    public record Student(
            String name,
            String programCode,
            String degree,
            String major,
            String minor,
            String catalogYear,
            String entranceTerm,
            String classLevel,
            String preparedOn) {
    }

    /** The degree-level unit and GPA totals STARS prints near the top. */
    public record Units(
            Double required,
            Double earned,
            Double inProgress,
            Double needed,
            Double transferred,
            Double cumulativeGpa) {
    }

    /**
     * One course row. STARS truncates the title column at 29 characters, so
     * {@code title} is only the full title when {@code titleSource} is CATALOG.
     * See {@link TitleSource}.
     */
    public record Course(
            String code,
            String rawCode,
            String title,
            TitleSource titleSource,
            double units,
            String grade,
            String flag,
            CourseStatus status,
            Term term,
            int year,
            String termCode,
            Set<String> suffixes,
            boolean uscCourse) {

        /** True when the title we are showing may be missing characters off the end. */
        public boolean titleMayBeTruncated() {
            return titleSource == TitleSource.STARS_TRUNCATED
                    || titleSource == TitleSource.CATALOG_TRUNCATED;
        }

        /**
         * Codes to try against the course catalog, best first.
         *
         * STARS splits the official suffixes into their own column: "CSCI103" with an
         * "L" flag is the catalog's "CSCI 103L", and GE markers may be appended in
         * lower case ("PSYC 100Lg"). We try the most specific spelling first and fall
         * back to the bare code.
         */
        public List<String> lookupCandidates() {
            if (!uscCourse) return List.of();
            Set<String> out = new LinkedHashSet<>();
            boolean lab = suffixes.contains("L");
            String ge = suffixes.stream()
                    .filter(s -> !s.equals("L"))
                    .sorted()
                    .reduce("", String::concat)
                    .toLowerCase();
            if (lab && !ge.isEmpty()) out.add(code + ge);
            if (lab) out.add(code);
            if (!lab && !ge.isEmpty()) out.add(code + ge);
            out.add(code);
            if (lab && code.endsWith("L")) out.add(code.substring(0, code.length() - 1));
            return List.copyOf(out);
        }
    }

    /** Where the title we're showing came from. */
    public enum TitleSource {
        /** Full title, looked up in the course catalog by code. */
        CATALOG,
        /**
         * Looked up in the catalog, but the catalog's own title is exactly as long as
         * USC's 60-character title field, so USC may have cut it before we ever saw it
         * (EE 364 arrives from their API as "Probability and Statistics for Engineers
         * and Computer Scient"). Better than the STARS text and still not provably
         * whole, so it is shown with the same hint rather than as a correction.
         */
        CATALOG_TRUNCATED,
        /** Comfortably short, so STARS printed it whole. */
        STARS,
        /**
         * Long enough that STARS may have cut it off, and the catalog doesn't have
         * the course so we can't check. A title that reaches the 29-character column
         * width is indistinguishable from one STARS trimmed to fit, so this is
         * "possibly shortened" rather than a certainty: show it with a hint, not a
         * correction.
         */
        STARS_TRUNCATED
    }

    /** A top-level requirement block, e.g. "MAJOR REQUIREMENTS FOR ...". */
    public record Requirement(
            String status,
            String title,
            List<SubRequirement> subRequirements) {
    }

    /**
     * A numbered line inside a requirement block. {@code selectFrom} holds the
     * course codes STARS lists as acceptable when the sub-requirement is unmet,
     * which is what the planner needs to suggest a course.
     */
    public record SubRequirement(
            int number,
            String status,
            String title,
            List<String> courseCodes,
            String needs,
            String selectFromRaw,
            List<String> selectFrom) {
    }

    /** Builder-ish helper so the parser can collect warnings as it goes. */
    static List<String> newWarnings() {
        return new ArrayList<>();
    }
}
