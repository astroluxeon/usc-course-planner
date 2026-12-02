package com.astroluxeon.usccourseplanner.parser;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.Term;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts academic record information from a STARS report.
 *
 * Input is the text of a printed STARS report (see {@link StarsPdfTextExtractor}).
 * No Spring, no database: this is a pure function of the text so it can be unit
 * tested on a fixture string.
 *
 * How a STARS report is laid out
 * ------------------------------
 * The report is a sequence of blocks separated by lines of underscores. Each block
 * starts with a status and a title, then optionally unit/GPA totals, then numbered
 * sub-requirements, each of which may list course rows and the codes you can pick
 * from if it isn't satisfied yet.
 *
 * A course row looks like this (the column gaps are runs of spaces):
 *
 *     20253 CSCI103    L        4.0 B     Object Oriented Programming
 *     20263 CSCI201             4.0 RG >IPPrinciples of Software Develo
 *     +     20253 MATH225       4.0 C+    Linear Algebra and Linear Dif
 *
 * term code, course code, suffix flags, units, grade, optional course flag, title.
 * Two things make this harder than it looks:
 *
 *  1. The ">IP" flag runs straight into the title with no space.
 *  2. The space between department and number is inconsistent ("CSCI103",
 *     "EE 109", "EE   364"), because department is its own fixed-width column.
 *
 * Both are handled below by collapsing space runs and matching the columns
 * positionally rather than by exact spacing.
 *
 * The truncated title problem
 * ---------------------------
 * STARS hard-cuts the title column at {@value #STARS_TITLE_WIDTH} characters, so
 * "Discrete Methods in Computer Science" is printed as "Discrete Methods in
 * Computer" and "Principles of Software Development" as "Principles of Software
 * Develo". The characters are not in the PDF at all, so no amount of better text
 * extraction recovers them. The course code is reliable though, so the full title
 * is restored by looking the code up in the course catalog; see
 * {@link CourseTitleResolver} and {@link StarsReport.TitleSource}.
 *
 * Term codes
 * ----------
 * Five digits: four for the year, then 1 = Spring, 2 = Summer, 3 = Fall. So 20253
 * is Fall 2025 and 20271 is Spring 2027. (Stated in the report's own legend.)
 */
public class STARSReportParser {

    /** STARS cuts the title column at this many characters. */
    public static final int STARS_TITLE_WIDTH = 29;

    /**
     * Some of USC's own course records are stored cut at this many characters
     * (EE 364 arrives as "...for Engineers and Computer Scient"). Longer titles do
     * exist in the same data, so this is not a universal limit, but a catalog title
     * of exactly this length may have been cut upstream and can't be trusted as whole.
     */
    public static final int USC_TITLE_WIDTH = 60;

    /** Markers that tell us this really is a STARS report. */
    private static final List<String> REQUIRED_MARKERS = List.of("STARS", "PERTINENT DATA");

    /** Block separator: a run of underscores on its own line. */
    private static final Pattern BLOCK_SEPARATOR = Pattern.compile("^_{10,}$");

    /** Page furniture from printing the web page, dropped before parsing. */
    private static final Pattern PAGE_FURNITURE = Pattern.compile(
            "^(?:\\d{1,2}/\\d{1,2}/\\d{2,4},\\s*\\d{1,2}:\\d{2}\\s*(?:AM|PM)?.*"
            + "|https?://\\S*.*|USC STARS Report|Print Report|\\d+/\\d+)$",
            Pattern.CASE_INSENSITIVE);

    /** Everything from the legend on is reference text and internal audit copies. */
    private static final Pattern LEGEND_START = Pattern.compile("^\\**\\s*LEGEND\\s*\\**$");

    /**
     * A course row. Group names are used rather than indexes because there are
     * eight of them and two are optional.
     */
    private static final Pattern COURSE_ROW = Pattern.compile(
            "^(?<applied>[+\\-]\\s+)?"
            + "(?<term>\\d{5})\\s+"
            + "(?<ident>[A-Z][A-Z0-9:\\- ]*?[A-Z0-9])"
            + "(?:\\s+(?<suffixes>(?:[GLXMPW]\\s*){1,4}))?"
            + "\\s+(?<units>\\d{1,3}\\.\\d)\\s+"
            + "(?<grade>[A-Z]{1,2}[+\\-]?)"
            + "(?<rest>.*)$");

    /** A course flag printed immediately before the title, e.g. ">IP". */
    private static final Pattern COURSE_FLAG = Pattern.compile("^\\s*(>(?:IP|FF|EX|OS|D|Z|R|P))\\s*");

    /** "IP+ 3) COMPLETE THE FOLLOWING COURSES:" */
    private static final Pattern SUB_REQUIREMENT = Pattern.compile(
            "^(?<status>(?:IP)?\\s*[+\\-]?)\\s*(?<number>\\d{1,2})\\)\\s*(?<title>.*)$");

    /** "NO    MAJOR REQUIREMENTS FOR ..." */
    private static final Pattern BLOCK_STATUS = Pattern.compile("^(?<status>NO|OK|IP)\\s+(?<title>\\S.*)$");

    /** A STARS count line, e.g. "EARNED: 75.00 UNITS" or "1 COURSE TAKEN". */
    private static final Pattern COUNT_LINE = Pattern.compile(
            "^(?:\\(?\\s*\\d+(?:\\.\\d+)?\\s*(?:UNITS?|COURSES?|SUB-GROUPS?|GPA)\\b"
            + "|(?:EARNED|IN-PROCESS|IN-P|NEEDS)\\b)");

    private static final Pattern SELECT_FROM = Pattern.compile("^SELECT FROM:\\s*(.*)$");
    private static final Pattern NEEDS = Pattern.compile("^(?:-->\\s*)?NEEDS:\\s*(.*)$");
    private static final Pattern COURSE_CODE = Pattern.compile("\\b([A-Z]{2,5})\\s?(\\d{3}[A-Z]?)\\b");

    private static final Pattern PROGRAM_LINE = Pattern.compile("PROGRAM:\\s*(\\S+)(?:\\s+CATALOG YEAR:\\s*(\\S+))?");
    private static final Pattern NAME_LINE = Pattern.compile("STARS Report for\\s+(.+?)(?:\\s{2,}|\\s*ID#.*)?$");
    private static final Pattern ENTRANCE_LINE = Pattern.compile(
            "Term of USC Entrance\\s+(\\S+)(?:\\s+Current Class Level\\s+(\\S+))?");
    private static final Pattern MINOR_LINE = Pattern.compile("^MINOR:\\s*(.+?)(?:\\s{2,}\\d{5})?\\s*$");
    private static final Pattern PREPARED_LINE = Pattern.compile("PREPARED:\\s*(.+?)\\s*$");
    private static final Pattern DEGREE_UNITS_REQUIRED = Pattern.compile(
            "A MINIMUM OF\\s+(\\d+(?:\\.\\d+)?)\\s+UNITS IS REQUIRED FOR DEGREE");
    private static final Pattern UNITS_VALUE = Pattern.compile(
            "^(?:-->\\s*)?(EARNED|IN-PROCESS|NEEDS):\\s*(\\d+(?:\\.\\d+)?)\\s*UNITS");
    private static final Pattern GPA_VALUE = Pattern.compile("EARNED:\\s*(\\d+\\.\\d+)\\s*GPA");

    /** The "99993 TRNSFR WORK" row is a total, not a course. */
    private static final String TRANSFER_TOTAL_IDENT = "TRNSFR WORK";

    private final CourseTitleResolver titleResolver;

    /** Parses without catalog lookup: truncated titles stay truncated. */
    public STARSReportParser() {
        this(CourseTitleResolver.none());
    }

    public STARSReportParser(CourseTitleResolver titleResolver) {
        this.titleResolver = titleResolver == null ? CourseTitleResolver.none() : titleResolver;
    }

    /**
     * @param reportText text of a printed STARS report
     * @return the structured record
     * @throws StarsParseException if the text isn't a STARS report, or has no courses
     */
    public StarsReport parse(String reportText) {
        if (reportText == null || reportText.isBlank()) {
            throw new StarsParseException("There was no text to read in that report.");
        }
        for (String marker : REQUIRED_MARKERS) {
            if (!reportText.toUpperCase().contains(marker)) {
                throw new StarsParseException("That PDF doesn't look like a STARS report "
                        + "(no \"" + marker + "\" section). Upload the report from stars.usc.edu.");
            }
        }

        List<String> lines = clean(reportText);
        List<String> warnings = StarsReport.newWarnings();

        // Courses are keyed by code + term so the same course listed under several
        // requirements collapses to one entry, keeping the first (most complete) row.
        Map<String, StarsReport.Course> courses = new LinkedHashMap<>();
        List<StarsReport.Requirement> requirements = new ArrayList<>();
        Double transferredUnits = null;

        for (List<String> block : splitIntoBlocks(lines)) {
            BlockResult result = parseBlock(block, warnings);
            if (result.transferTotal() != null) {
                transferredUnits = result.transferTotal();
            }
            for (StarsReport.Course course : result.courses()) {
                courses.putIfAbsent(course.termCode() + " " + course.code(), course);
            }
            if (result.requirement() != null) {
                requirements.add(result.requirement());
            }
        }

        if (courses.isEmpty()) {
            throw new StarsParseException("We read that report but found no course rows in it. "
                    + "If it's an unusual format, send it to the team so we can add support for it.");
        }

        List<StarsReport.Course> resolved = resolveTitles(List.copyOf(courses.values()), warnings);
        StarsReport.Student student = parseStudent(lines);
        StarsReport.Units units = parseUnits(lines, transferredUnits);

        validate(student, units, resolved, warnings);
        return new StarsReport(student, units, resolved, List.copyOf(requirements), List.copyOf(warnings));
    }

    // ---- preprocessing ----

    /** Drops page headers, footers and everything from the legend on. */
    private static List<String> clean(String text) {
        List<String> out = new ArrayList<>();
        for (String raw : text.split("\n", -1)) {
            String line = collapse(raw);
            if (line.isEmpty() || PAGE_FURNITURE.matcher(line).matches()) continue;
            if (LEGEND_START.matcher(line).matches()) break;
            out.add(line);
        }
        return out;
    }

    /** Trims and collapses runs of whitespace to single spaces, leaving ">IP" joins alone. */
    private static String collapse(String line) {
        return line.replace(' ', ' ').replaceAll("\\s+", " ").trim();
    }

    private static List<List<String>> splitIntoBlocks(List<String> lines) {
        List<List<String>> blocks = new ArrayList<>();
        List<String> current = new ArrayList<>();
        for (String line : lines) {
            if (BLOCK_SEPARATOR.matcher(line).matches()) {
                if (!current.isEmpty()) blocks.add(current);
                current = new ArrayList<>();
            } else {
                current.add(line);
            }
        }
        if (!current.isEmpty()) blocks.add(current);
        return blocks;
    }

    // ---- blocks ----

    private record BlockResult(StarsReport.Requirement requirement,
                               List<StarsReport.Course> courses,
                               Double transferTotal) {
    }

    private BlockResult parseBlock(List<String> block, List<String> warnings) {
        List<StarsReport.Course> courses = new ArrayList<>();
        List<StarsReport.SubRequirement> subs = new ArrayList<>();
        Double transferTotal = null;

        String blockStatus = null;
        StringBuilder blockTitle = new StringBuilder();
        boolean titleOpen = true;
        boolean subTitleOpen = false;

        // State for the sub-requirement being built.
        Integer subNumber = null;
        String subStatus = null;
        StringBuilder subTitle = new StringBuilder();
        List<String> subCourses = new ArrayList<>();
        String subNeeds = null;
        StringBuilder selectFrom = new StringBuilder();
        boolean selectFromOpen = false;

        for (String line : block) {
            Matcher row = COURSE_ROW.matcher(line);
            if (row.matches()) {
                selectFromOpen = false;
                titleOpen = false;
                subTitleOpen = false;
                ParsedRow parsed = toCourse(row, warnings);
                if (parsed == null) {
                    continue;
                }
                if (parsed.transferTotal() != null) {
                    transferTotal = parsed.transferTotal();
                    continue;
                }
                courses.add(parsed.course());
                if (subNumber != null) subCourses.add(parsed.course().code());
                continue;
            }

            Matcher sub = SUB_REQUIREMENT.matcher(line);
            if (sub.matches()) {
                if (subNumber != null) {
                    subs.add(buildSub(subNumber, subStatus, subTitle, subCourses, subNeeds, selectFrom));
                }
                titleOpen = false;
                selectFromOpen = false;
                subTitleOpen = true;
                subNumber = Integer.parseInt(sub.group("number"));
                subStatus = collapse(sub.group("status")).replace(" ", "");
                subTitle = new StringBuilder(sub.group("title").trim());
                if (subTitle.toString().endsWith(":")) subTitleOpen = false;
                subCourses = new ArrayList<>();
                subNeeds = null;
                selectFrom = new StringBuilder();
                continue;
            }

            Matcher selects = SELECT_FROM.matcher(line);
            if (selects.matches()) {
                selectFromOpen = true;
                titleOpen = false;
                subTitleOpen = false;
                if (!selectFrom.isEmpty()) selectFrom.append(' ');
                selectFrom.append(selects.group(1).trim());
                continue;
            }

            Matcher needs = NEEDS.matcher(line);
            if (needs.matches()) {
                selectFromOpen = false;
                titleOpen = false;
                subTitleOpen = false;
                if (subNumber != null) subNeeds = needs.group(1).trim();
                continue;
            }

            // A "SELECT FROM:" list can run over several lines of bare course codes.
            if (selectFromOpen && isCodeListContinuation(line)) {
                selectFrom.append(' ').append(line);
                continue;
            }
            selectFromOpen = false;

            if (line.startsWith("NOTE")) {
                titleOpen = false;
                subTitleOpen = false;
                continue;
            }

            if (blockStatus == null && blockTitle.isEmpty()) {
                Matcher status = BLOCK_STATUS.matcher(line);
                if (status.matches()) {
                    blockStatus = status.group("status");
                    blockTitle.append(status.group("title").trim());
                    if (blockTitle.toString().endsWith(":")) titleOpen = false;
                    continue;
                }
            }

            // Continuation of a wrapped title, block-level or sub-requirement.
            if (isTitleContinuation(line)) {
                if (subTitleOpen && subNumber != null && !subTitle.isEmpty()) {
                    subTitle.append(' ').append(line);
                    if (line.endsWith(":")) subTitleOpen = false;
                } else if (titleOpen && !blockTitle.isEmpty()) {
                    blockTitle.append(' ').append(line);
                    if (line.endsWith(":")) titleOpen = false;
                }
                continue;
            }

            if (blockTitle.isEmpty() && isSectionHeading(line)) {
                blockTitle.append(line);
                titleOpen = false;
            }
        }

        if (subNumber != null) {
            subs.add(buildSub(subNumber, subStatus, subTitle, subCourses, subNeeds, selectFrom));
        }

        StarsReport.Requirement requirement = null;
        if (!blockTitle.isEmpty() && (blockStatus != null || !subs.isEmpty() || !courses.isEmpty())) {
            requirement = new StarsReport.Requirement(blockStatus, tidy(blockTitle.toString()), List.copyOf(subs));
        }
        return new BlockResult(requirement, courses, transferTotal);
    }

    private static StarsReport.SubRequirement buildSub(int number, String status, StringBuilder title,
                                                       List<String> courseCodes, String needs,
                                                       StringBuilder selectFrom) {
        String raw = selectFrom.toString().trim();
        return new StarsReport.SubRequirement(
                number,
                status == null || status.isEmpty() ? null : status,
                tidy(title.toString()),
                List.copyOf(courseCodes),
                needs,
                raw.isEmpty() ? null : raw,
                extractCourseCodes(raw));
    }

    /** True for a line that is only course codes, i.e. more "SELECT FROM" entries. */
    private static boolean isCodeListContinuation(String line) {
        if (!line.matches("[A-Z0-9()\\s]+")) return false;
        if (line.matches(".*\\b(?:COURSES?|UNITS?|TAKEN|EARNED|SUB-GROUPS?|NOTE|CATEGORY)\\b.*")) return false;
        return COURSE_CODE.matcher(line).find() || line.matches(".*\\bTO\\b.*");
    }

    /**
     * All-caps prose that continues a wrapped requirement title.
     *
     * The tricky part is telling prose apart from the count lines STARS prints
     * underneath a requirement. Counts either start with a keyword ("EARNED:",
     * "IN-PROCESS:") or with the number itself ("1 COURSE TAKEN", "2 SUB-GROUPS"),
     * so they're rejected by shape. Prose that merely mentions units, such as
     * "WITH AT LEAST 64 UNITS COMPLETED AT USC:", starts with a word and is kept.
     */
    private static boolean isTitleContinuation(String line) {
        if (COUNT_LINE.matcher(line).find()) return false;
        if (line.startsWith("NOTE") || line.startsWith("IN-P") || line.startsWith("-->")) return false;
        if (line.startsWith("***") || line.startsWith("###")) return false;
        if (line.startsWith("SELECT FROM")) return false;
        return line.matches("[A-Z0-9 ,.:;/()\"'&\\-]+") && line.length() > 3;
    }

    private static boolean isSectionHeading(String line) {
        return line.endsWith(":") && line.matches("[A-Z0-9 ,.:/()\\-]+");
    }

    private static String tidy(String title) {
        return collapse(title).replaceAll("\\s*:$", "").trim();
    }

    // ---- course rows ----

    private record ParsedRow(StarsReport.Course course, Double transferTotal) {
    }

    private ParsedRow toCourse(Matcher row, List<String> warnings) {
        String termCode = row.group("term");
        String rawIdent = collapse(row.group("ident"));
        String suffixGroup = row.group("suffixes");
        double units = Double.parseDouble(row.group("units"));
        String grade = row.group("grade");

        String rest = row.group("rest");
        Matcher flagMatcher = COURSE_FLAG.matcher(rest);
        String flag = null;
        if (flagMatcher.find()) {
            flag = flagMatcher.group(1);
            rest = rest.substring(flagMatcher.end());
        }
        String title = rest.trim();

        if (rawIdent.equals(TRANSFER_TOTAL_IDENT)) {
            return new ParsedRow(null, units);
        }

        Set<String> suffixes = suffixGroup == null
                ? Set.of()
                : new LinkedHashSet<>(Arrays.asList(suffixGroup.replaceAll("\\s+", "").split("")));

        boolean uscCourse = COURSE_CODE.matcher(rawIdent).matches();
        String code = uscCourse ? normalizeCode(rawIdent, suffixes) : rawIdent;

        Term term;
        int year;
        try {
            year = Integer.parseInt(termCode.substring(0, 4));
            term = termFromCode(termCode);
        } catch (RuntimeException e) {
            warnings.add("Skipped a row with an unreadable term code \"" + termCode + "\" (" + code + ").");
            return null;
        }

        CourseStatus status = statusFor(grade, flag);
        // A title filling the column exactly is the signature of one trimmed to fit.
        // A title cut at the width whose last character was a space comes through one
        // short, so it can't be told apart from a genuinely 28-character title: we
        // leave those unflagged rather than cry wolf on every title that happens to
        // be that long. The catalog is what actually fixes a truncated title; this
        // flag only decides whether the UI admits it couldn't.
        StarsReport.TitleSource source = title.length() >= STARS_TITLE_WIDTH
                ? StarsReport.TitleSource.STARS_TRUNCATED
                : StarsReport.TitleSource.STARS;

        return new ParsedRow(new StarsReport.Course(code, rawIdent, title, source, units, grade, flag,
                status, term, year, termCode, Set.copyOf(suffixes), uscCourse), null);
    }

    /** "CSCI103" with an L suffix becomes "CSCI 103L"; "EE   364" becomes "EE 364". */
    static String normalizeCode(String rawIdent, Set<String> suffixes) {
        Matcher m = COURSE_CODE.matcher(collapse(rawIdent));
        if (!m.matches()) return collapse(rawIdent);
        String code = m.group(1) + " " + m.group(2);
        if (suffixes.contains("L") && !code.endsWith("L")) code += "L";
        return code;
    }

    /** Last digit of the term code: 1 Spring, 2 Summer, 3 Fall. */
    static Term termFromCode(String termCode) {
        return switch (termCode.charAt(4)) {
            case '1' -> Term.SPRING;
            case '2' -> Term.SUMMER;
            case '3' -> Term.FALL;
            default -> throw new IllegalArgumentException("Unknown term suffix in " + termCode);
        };
    }

    /**
     * TR is transfer credit, RG (or an in-progress flag) is this term's registration,
     * and the codes for a grade that hasn't landed yet count as in progress too.
     * Anything else is a real grade, so the course is done.
     */
    static CourseStatus statusFor(String grade, String flag) {
        if (">IP".equals(flag)) return CourseStatus.INPROGRESS;
        return switch (grade) {
            case "TR" -> CourseStatus.TRANSFERRED;
            case "RG", "IN", "IX", "MG", "NS" -> CourseStatus.INPROGRESS;
            default -> CourseStatus.COMPLETED;
        };
    }

    // ---- titles ----

    /** Replaces STARS' cut-off titles with the catalog's full ones where we can. */
    private List<StarsReport.Course> resolveTitles(List<StarsReport.Course> courses, List<String> warnings) {
        List<StarsReport.Course> out = new ArrayList<>(courses.size());
        int restored = 0;
        int stillShort = 0;
        int cappedByUsc = 0;

        for (StarsReport.Course course : courses) {
            String full = null;
            for (String candidate : course.lookupCandidates()) {
                full = titleResolver.titleFor(candidate);
                if (full != null && !full.isBlank()) break;
            }
            if (full != null && !full.isBlank()) {
                // After a lookup we know for certain whether STARS had shortened it:
                // the catalog title simply differs from what the report printed.
                String catalogTitle = full.trim();
                if (!catalogTitle.equals(course.title())) restored++;
                StarsReport.TitleSource source = catalogTitle.length() == USC_TITLE_WIDTH
                        ? StarsReport.TitleSource.CATALOG_TRUNCATED
                        : StarsReport.TitleSource.CATALOG;
                if (source == StarsReport.TitleSource.CATALOG_TRUNCATED) cappedByUsc++;
                out.add(new StarsReport.Course(course.code(), course.rawCode(), catalogTitle,
                        source, course.units(), course.grade(), course.flag(),
                        course.status(), course.term(), course.year(), course.termCode(),
                        course.suffixes(), course.uscCourse()));
            } else {
                if (course.titleMayBeTruncated()) stillShort++;
                out.add(course);
            }
        }

        if (restored > 0) {
            warnings.add(restored == 1
                    ? "1 course title was shortened by STARS and has been restored from the course catalog."
                    : restored + " course titles were shortened by STARS and have been restored"
                      + " from the course catalog.");
        }
        if (cappedByUsc > 0) {
            warnings.add(cappedByUsc + (cappedByUsc == 1 ? " course title is" : " course titles are")
                    + " exactly 60 characters in USC's course data, the length at which some of"
                    + " their records are cut off, so the end may be missing at the source.");
        }
        if (stillShort > 0) {
            warnings.add(stillShort + (stillShort == 1 ? " course title may be" : " course titles may be")
                    + " shortened by STARS. Those courses aren't in the catalog yet, so the shortened"
                    + " text is shown as-is.");
        }
        return List.copyOf(out);
    }

    // ---- header ----

    private static StarsReport.Student parseStudent(List<String> lines) {
        String name = null, program = null, catalogYear = null, degree = null, major = null;
        String minor = null, entrance = null, classLevel = null, prepared = null;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);

            Matcher nameMatcher = NAME_LINE.matcher(line);
            if (name == null && nameMatcher.find()) {
                name = nameMatcher.group(1).replaceAll("\\s*ID#.*$", "").trim();
            }
            Matcher programMatcher = PROGRAM_LINE.matcher(line);
            if (program == null && programMatcher.find()) {
                program = programMatcher.group(1);
                if (programMatcher.group(2) != null) catalogYear = programMatcher.group(2);
            }
            Matcher entranceMatcher = ENTRANCE_LINE.matcher(line);
            if (entrance == null && entranceMatcher.find()) {
                entrance = entranceMatcher.group(1);
                classLevel = entranceMatcher.group(2);
            }
            Matcher minorMatcher = MINOR_LINE.matcher(line);
            if (minor == null && minorMatcher.matches()) {
                minor = minorMatcher.group(1).replaceAll("\\s*\\d{5}\\s*$", "").trim();
            }
            Matcher preparedMatcher = PREPARED_LINE.matcher(line);
            if (prepared == null && preparedMatcher.find()) {
                prepared = preparedMatcher.group(1).trim();
            }
            // The degree line is followed by the major on the next line.
            if (degree == null && line.matches("(?:BACHELOR|MASTER|DOCTOR) OF .+")) {
                degree = line;
                if (i + 1 < lines.size()) {
                    String next = lines.get(i + 1);
                    if (next.matches("[A-Z /&\\-]+") && next.length() > 3) major = next;
                }
            }
        }
        return new StarsReport.Student(name, program, degree, major, minor, catalogYear,
                entrance, classLevel, prepared);
    }

    /**
     * Degree-level totals. The strings EARNED / IN-PROCESS / NEEDS appear under most
     * requirements, so these are read only from the block that states the degree
     * unit minimum, and the GPA only from the cumulative-GPA block.
     */
    private static StarsReport.Units parseUnits(List<String> lines, Double transferred) {
        Double required = null, earned = null, inProgress = null, needed = null, gpa = null;
        boolean inUnitsBlock = false;
        boolean inGpaBlock = false;

        for (String line : lines) {
            Matcher requiredMatcher = DEGREE_UNITS_REQUIRED.matcher(line);
            if (requiredMatcher.find()) {
                required = Double.valueOf(requiredMatcher.group(1));
                inUnitsBlock = true;
                inGpaBlock = false;
                continue;
            }
            if (line.contains("CUMULATIVE GPA REQUIRED OF ALL USC BACCALAUREATE")) {
                inGpaBlock = true;
                inUnitsBlock = false;
                continue;
            }
            if (inUnitsBlock) {
                Matcher value = UNITS_VALUE.matcher(line);
                if (value.find()) {
                    double amount = Double.parseDouble(value.group(2));
                    switch (value.group(1)) {
                        case "EARNED" -> earned = amount;
                        case "IN-PROCESS" -> inProgress = amount;
                        case "NEEDS" -> needed = amount;
                        default -> { }
                    }
                    continue;
                }
                if (BLOCK_STATUS.matcher(line).matches()) inUnitsBlock = false;
            }
            if (inGpaBlock) {
                Matcher gpaMatcher = GPA_VALUE.matcher(line);
                if (gpaMatcher.find()) {
                    gpa = Double.valueOf(gpaMatcher.group(1));
                    inGpaBlock = false;
                }
            }
        }
        return new StarsReport.Units(required, earned, inProgress, needed, transferred, gpa);
    }

    /**
     * Pulls the individual course codes out of a "SELECT FROM" list.
     *
     * A list written as a range ("MATH400 TO MATH499") is left empty on purpose:
     * its endpoints aren't two choices, and listing them as if they were would be
     * wrong. Callers fall back to {@code selectFromRaw} for those.
     */
    static List<String> extractCourseCodes(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        if (raw.matches(".*\\bTO\\b.*")) return List.of();
        Set<String> codes = new LinkedHashSet<>();
        Matcher m = COURSE_CODE.matcher(raw);
        while (m.find()) {
            codes.add(m.group(1) + " " + m.group(2));
        }
        return List.copyOf(codes);
    }

    // ---- validation ----

    /**
     * Sanity checks on a report we did manage to read. None of these stop the upload;
     * they go to the student as warnings next to the results, because a STARS report
     * that parses oddly is usually still mostly right and worth showing.
     */
    private static void validate(StarsReport.Student student, StarsReport.Units units,
                                 List<StarsReport.Course> courses, List<String> warnings) {
        if (student.name() == null) {
            warnings.add("Couldn't find the student name in the report header.");
        }
        if (student.major() == null && student.programCode() == null) {
            warnings.add("Couldn't find the degree program in the report header. "
                    + "Requirement matching may be incomplete.");
        }

        double counted = courses.stream()
                .filter(c -> c.status() != CourseStatus.TRANSFERRED)
                .mapToDouble(StarsReport.Course::units)
                .sum();
        if (units.earned() != null && units.inProgress() != null) {
            double expected = units.earned() + units.inProgress();
            // Transfer credit is counted in the degree totals but not in the USC rows,
            // so compare against the non-transfer rows with a generous tolerance.
            if (counted > 0 && expected > 0 && counted - expected > 12.0) {
                warnings.add(String.format(
                        "Course rows add up to %.1f units but the report's own total is %.1f. "
                        + "Some rows may have been read twice.", counted, expected));
            }
        }

        if (units.required() != null && units.required() < 60) {
            warnings.add("The degree unit minimum read as " + units.required()
                    + ", which is unusually low. Check the Units Required section.");
        }

        long undated = courses.stream().filter(c -> c.year() < 1900 || c.year() > 2100).count();
        if (undated > 0) {
            warnings.add(undated + " course row" + (undated == 1 ? "" : "s") + " had an out-of-range term.");
        }

        long inProgress = courses.stream().filter(c -> c.status() == CourseStatus.INPROGRESS).count();
        if (inProgress == 0) {
            warnings.add("No in-progress courses were found. If you're registered this term, "
                    + "the report may have been generated before registration.");
        }
    }
}
