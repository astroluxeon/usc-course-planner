package com.astroluxeon.usccourseplanner.parser;

import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Parser tests run on src/test/resources/stars/sample-report.txt, a stand-in built
 * from a real report's layout with invented student data. The fixture is text rather
 * than a PDF so these stay fast unit tests with no Spring context and no database.
 *
 * It deliberately includes the awkward parts of the real format: inconsistent
 * spacing between department and number, the ">IP" flag running into the title,
 * titles cut off at the column width, the same course listed under several
 * requirements, a transfer-total row, and a legend at the end whose example rows
 * must not be mistaken for courses.
 */
class STARSReportParserTest {

    /** Stands in for the course catalog; only some courses are known, as in real life. */
    private static final Map<String, String> CATALOG = Map.of(
            "CSCI 103L", "Introduction to Programming",
            "CSCI 104L", "Data Structures and Object Oriented Design",
            "CSCI 170", "Discrete Methods in Computer Science",
            "CSCI 201", "Principles of Software Development",
            "WRIT 150", "Writing and Critical Reasoning");

    private static final CourseTitleResolver RESOLVER = CATALOG::get;

    private static String fixture() throws IOException {
        try (InputStream in = STARSReportParserTest.class
                .getResourceAsStream("/stars/sample-report.txt")) {
            assertThat(in).as("fixture on classpath").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static StarsReport parse() throws IOException {
        return new STARSReportParser(RESOLVER).parse(fixture());
    }

    private static StarsReport.Course course(StarsReport report, String code) {
        Optional<StarsReport.Course> found = report.courses().stream()
                .filter(c -> c.code().equals(code))
                .findFirst();
        assertThat(found).as("course " + code + " in " + report.courses().stream()
                .map(StarsReport.Course::code).toList()).isPresent();
        return found.get();
    }

    @Test
    void readsTheStudentHeader() throws IOException {
        StarsReport.Student student = parse().student();

        assertThat(student.name()).isEqualTo("Testy Trojan");
        assertThat(student.programCode()).isEqualTo("2057");
        assertThat(student.catalogYear()).isEqualTo("20253");
        assertThat(student.degree()).isEqualTo("BACHELOR OF SCIENCE");
        assertThat(student.major()).isEqualTo("COMPUTER ENGINEERING/COMPUTER SCIENCE");
        assertThat(student.minor()).isEqualTo("Mathematics");
        assertThat(student.entranceTerm()).isEqualTo("20253");
        assertThat(student.classLevel()).isEqualTo("Junior");
        assertThat(student.preparedOn()).isEqualTo("01/14/27 - 09:12");
    }

    /** The student's USC ID is in the report but is deliberately never extracted. */
    @Test
    void doesNotCaptureTheStudentIdNumber() throws IOException {
        StarsReport.Student student = parse().student();

        assertThat(student.toString()).doesNotContain("0000000000");
        assertThat(student.name()).doesNotContain("ID#");
    }

    @Test
    void readsDegreeUnitTotalsAndGpa() throws IOException {
        StarsReport.Units units = parse().units();

        assertThat(units.required()).isEqualTo(128.0);
        assertThat(units.earned()).isEqualTo(60.0);
        assertThat(units.inProgress()).isEqualTo(38.0);
        assertThat(units.needed()).isEqualTo(30.0);
        assertThat(units.cumulativeGpa()).isEqualTo(3.400);
    }

    /** "99993 TRNSFR WORK 24.0 TR" is a total, not a course anyone enrolled in. */
    @Test
    void treatsTheTransferTotalRowAsATotalNotACourse() throws IOException {
        StarsReport report = parse();

        assertThat(report.units().transferred()).isEqualTo(24.0);
        assertThat(report.courses()).noneMatch(c -> c.code().contains("TRNSFR"));
    }

    /**
     * A course listed under three different requirements is still one course. The
     * fixture lists CSCI103, CSCI170, CSCI104, EE 109, PSYC100, CSCI201 and EE 364
     * twice each.
     */
    @Test
    void collapsesCoursesRepeatedUnderSeveralRequirements() throws IOException {
        StarsReport report = parse();

        assertThat(report.courses()).hasSize(9);
        assertThat(report.courses().stream().map(StarsReport.Course::code))
                .containsExactlyInAnyOrder("CSCI 103L", "CSCI 170", "WRIT 150", "CSCI 104L",
                        "EE 109L", "PSYC 100L", "CSCI 201", "EE 364", "AP68:COMP");
    }

    /**
     * STARS puts the department in its own column and the lab suffix in another, so
     * "CSCI103" + an L flag is the catalog's "CSCI 103L", and "EE   364" is "EE 364".
     */
    @Test
    void normalizesCourseCodesIncludingTheLabSuffix() throws IOException {
        StarsReport report = parse();

        assertThat(course(report, "CSCI 103L").rawCode()).isEqualTo("CSCI103");
        assertThat(course(report, "CSCI 103L").suffixes()).contains("L");
        assertThat(course(report, "EE 109L").rawCode()).isEqualTo("EE 109");
        assertThat(course(report, "EE 364").rawCode()).isEqualTo("EE 364");
        assertThat(course(report, "PSYC 100L").suffixes()).containsExactlyInAnyOrder("L", "G");
    }

    /** Lab and GE suffix spellings the catalog might use, most specific first. */
    @Test
    void offersCatalogSpellingsToLookUp() throws IOException {
        assertThat(course(parse(), "PSYC 100L").lookupCandidates())
                .containsExactly("PSYC 100Lg", "PSYC 100L", "PSYC 100");
    }

    /** Five digits: four for the year, then 1 Spring, 2 Summer, 3 Fall. */
    @Test
    void readsTermCodes() throws IOException {
        StarsReport report = parse();

        assertThat(course(report, "CSCI 103L").term()).isEqualTo(Term.FALL);
        assertThat(course(report, "CSCI 103L").year()).isEqualTo(2025);
        assertThat(course(report, "CSCI 104L").term()).isEqualTo(Term.SPRING);
        assertThat(course(report, "CSCI 104L").year()).isEqualTo(2026);
        assertThat(course(report, "AP68:COMP").term()).isEqualTo(Term.SUMMER);
        assertThat(course(report, "AP68:COMP").year()).isEqualTo(2024);
    }

    @Test
    void mapsGradesToCourseStatus() throws IOException {
        StarsReport report = parse();

        assertThat(course(report, "CSCI 103L").status()).isEqualTo(CourseStatus.COMPLETED);
        assertThat(course(report, "CSCI 103L").grade()).isEqualTo("B");
        assertThat(course(report, "CSCI 201").status()).isEqualTo(CourseStatus.INPROGRESS);
        assertThat(course(report, "AP68:COMP").status()).isEqualTo(CourseStatus.TRANSFERRED);
    }

    /**
     * The in-progress flag is printed with no space before the title
     * ("4.0 RG >IPPrinciples of Software Develo"), so it has to be split off
     * rather than left glued to the front of the name.
     */
    @Test
    void separatesTheInProgressFlagFromTheTitle() throws IOException {
        StarsReport.Course csci201 = course(parse(), "CSCI 201");

        assertThat(csci201.flag()).isEqualTo(">IP");
        assertThat(csci201.title()).doesNotStartWith(">IP").doesNotContain(">IP");
    }

    /**
     * The point of the whole exercise: STARS prints "Principles of Software Develo",
     * and the catalog turns it back into "Principles of Software Development".
     */
    @Test
    void restoresTitlesStarsCutOffUsingTheCatalog() throws IOException {
        StarsReport report = parse();

        assertThat(course(report, "CSCI 201").title()).isEqualTo("Principles of Software Development");
        assertThat(course(report, "CSCI 201").titleSource()).isEqualTo(StarsReport.TitleSource.CATALOG);

        assertThat(course(report, "CSCI 170").title()).isEqualTo("Discrete Methods in Computer Science");
        assertThat(course(report, "CSCI 104L").title()).isEqualTo("Data Structures and Object Oriented Design");
        assertThat(course(report, "WRIT 150").title()).isEqualTo("Writing and Critical Reasoning");
    }

    /** No catalog entry means the shortened text stays, flagged so the UI can say so. */
    @Test
    void flagsShortenedTitlesItCannotRestore() throws IOException {
        StarsReport.Course ee364 = course(parse(), "EE 364");

        assertThat(ee364.title()).isEqualTo("Probability and Statistics fo");
        assertThat(ee364.titleSource()).isEqualTo(StarsReport.TitleSource.STARS_TRUNCATED);
        assertThat(ee364.titleMayBeTruncated()).isTrue();
    }

    /**
     * Some of USC's records are stored cut at 60 characters, so a catalog title of
     * exactly that length may be missing its end. Showing it as a plain correction
     * would claim more than we know.
     */
    @Test
    void flagsCatalogTitlesThatFillUscsOwnTitleField() throws IOException {
        String uscCapped = "Probability and Statistics for Engineers and Computer Scient";
        assertThat(uscCapped).hasSize(STARSReportParser.USC_TITLE_WIDTH);

        StarsReport report = new STARSReportParser(code -> "EE 364".equals(code) ? uscCapped : null)
                .parse(fixture());
        StarsReport.Course ee364 = course(report, "EE 364");

        assertThat(ee364.title()).isEqualTo(uscCapped);
        assertThat(ee364.titleSource()).isEqualTo(StarsReport.TitleSource.CATALOG_TRUNCATED);
        assertThat(ee364.titleMayBeTruncated()).isTrue();
        assertThat(report.warnings())
                .anySatisfy(w -> assertThat(w).contains("exactly 60 characters"));
    }

    /** Titles longer than 60 exist in USC's data, so those are evidently whole. */
    @Test
    void trustsCatalogTitlesLongerThanSixtyCharacters() throws IOException {
        String longTitle = "Sustainability in the Environment: Infrastructures, Urban Landscapes, and Buildings";
        StarsReport report = new STARSReportParser(code -> "EE 364".equals(code) ? longTitle : null)
                .parse(fixture());

        assertThat(course(report, "EE 364").titleSource()).isEqualTo(StarsReport.TitleSource.CATALOG);
    }

    /** A catalog title comfortably short of USC's cap is trustworthy. */
    @Test
    void treatsShortCatalogTitlesAsComplete() throws IOException {
        assertThat(course(parse(), "CSCI 201").titleSource())
                .isEqualTo(StarsReport.TitleSource.CATALOG);
    }

    @Test
    void leavesShortTitlesAlone() throws IOException {
        StarsReport.Course psyc = course(parse(), "PSYC 100L");

        assertThat(psyc.title()).isEqualTo("Introduction to Psychology");
        assertThat(psyc.titleSource()).isEqualTo(StarsReport.TitleSource.STARS);
        assertThat(psyc.titleMayBeTruncated()).isFalse();
    }

    @Test
    void withoutACatalogTitlesStayAsStarsPrintedThem() throws IOException {
        StarsReport report = new STARSReportParser().parse(fixture());

        assertThat(course(report, "CSCI 201").title()).isEqualTo("Principles of Software Develo");
        assertThat(course(report, "CSCI 201").titleSource())
                .isEqualTo(StarsReport.TitleSource.STARS_TRUNCATED);
    }

    @Test
    void reportsWhichTitlesItRepairedAndWhichItCouldNot() throws IOException {
        assertThat(parse().warnings())
                .anySatisfy(w -> assertThat(w).contains("restored from the course catalog"))
                .anySatisfy(w -> assertThat(w).contains("may be shortened"));
    }

    @Test
    void readsRequirementBlocksAndTheirStatus() throws IOException {
        StarsReport report = parse();

        assertThat(report.requirements())
                .anySatisfy(r -> {
                    assertThat(r.title()).isEqualTo("MAJOR REQUIREMENTS FOR COMPUTER ENGINEERING AND COMPUTER SCIENCE");
                    assertThat(r.status()).isEqualTo("NO");
                    assertThat(r.subRequirements()).hasSize(4);
                });
    }

    /** A NOTE under a requirement is not more of the requirement's title. */
    @Test
    void doesNotAbsorbNoteTextIntoTitles() throws IOException {
        StarsReport report = parse();

        assertThat(report.requirements()).allSatisfy(r -> {
            assertThat(r.title()).doesNotContain("FIRST YEAR FRESHMAN");
            assertThat(r.title()).doesNotContain("University honors");
        });
    }

    /** Prose that mentions units belongs in the title; the count lines underneath don't. */
    @Test
    void keepsWrappedTitlesButNotCountLines() throws IOException {
        StarsReport report = parse();

        assertThat(report.requirements())
                .anySatisfy(r -> assertThat(r.title())
                        .isEqualTo("A MINIMUM OF 128 UNITS IS REQUIRED FOR DEGREE COMPLETION, "
                                + "WITH AT LEAST 64 UNITS COMPLETED AT USC"));
        assertThat(report.requirements()).allSatisfy(r ->
                assertThat(r.title()).doesNotContain("EARNED").doesNotContain("IN-PROCESS"));
    }

    @Test
    void readsSubRequirementCoursesNeedsAndChoices() throws IOException {
        StarsReport.Requirement major = parse().requirements().stream()
                .filter(r -> r.title().startsWith("MAJOR REQUIREMENTS"))
                .findFirst().orElseThrow();

        StarsReport.SubRequirement core = major.subRequirements().get(0);
        assertThat(core.number()).isEqualTo(1);
        assertThat(core.status()).isEqualTo("+");
        assertThat(core.title()).isEqualTo("COMPLETE THE FOLLOWING CORE COURSES (GRADE OF \"C\" OR BETTER IS REQUIRED)");
        assertThat(core.courseCodes()).containsExactly("CSCI 103L", "CSCI 170", "CSCI 104L");

        StarsReport.SubRequirement additional = major.subRequirements().get(1);
        assertThat(additional.status()).isEqualTo("IP-");
        assertThat(additional.needs()).isEqualTo("1 COURSE");
        assertThat(additional.selectFrom()).containsExactly("EE 457");
    }

    /** A "SELECT FROM" list can run over several lines of bare course codes. */
    @Test
    void readsChoiceListsThatWrapOntoMoreLines() throws IOException {
        StarsReport.SubRequirement electives = parse().requirements().stream()
                .filter(r -> r.title().startsWith("MAJOR REQUIREMENTS"))
                .findFirst().orElseThrow()
                .subRequirements().get(2);

        assertThat(electives.needs()).isEqualTo("8.00 UNITS");
        assertThat(electives.selectFrom())
                .containsExactly("CSCI 310", "CSCI 360", "CSCI 420", "CSCI 426", "CSCI 445", "EE 451");
    }

    /**
     * "MATH400 TO MATH499" is a range, so its endpoints are not two courses to pick
     * from. The raw text is kept instead so the UI can show what STARS actually said.
     */
    @Test
    void doesNotTurnARangeIntoTwoChoices() throws IOException {
        StarsReport.SubRequirement range = parse().requirements().stream()
                .filter(r -> r.title().startsWith("MAJOR REQUIREMENTS"))
                .findFirst().orElseThrow()
                .subRequirements().get(3);

        assertThat(range.selectFrom()).isEmpty();
        assertThat(range.selectFromRaw()).isEqualTo("MATH400 TO MATH499");
    }

    /** A category, not a course list. */
    @Test
    void keepsCategoryChoicesAsRawText() throws IOException {
        StarsReport.SubRequirement ge = parse().requirements().stream()
                .filter(r -> r.title().startsWith("GENERAL EDUCATION"))
                .findFirst().orElseThrow()
                .subRequirements().get(0);

        assertThat(ge.selectFromRaw()).isEqualTo("CATEGORY GE-B");
        assertThat(ge.selectFrom()).isEmpty();
    }

    /** The legend's example rows look like course rows but must not become courses. */
    @Test
    void stopsAtTheLegend() throws IOException {
        StarsReport report = parse();

        assertThat(report.courses()).noneMatch(c -> c.code().startsWith("ZZZZ"));
        assertThat(report.requirements()).noneMatch(r -> r.title().contains("REGISTRATION TERMS"));
    }

    /** Page headers and footers from printing the web page are dropped. */
    @Test
    void ignoresPrintedPageFurniture() throws IOException {
        StarsReport report = parse();

        assertThat(report.requirements()).allSatisfy(r ->
                assertThat(r.title()).doesNotContain("stars.usc.edu").doesNotContain("USC STARS Report"));
    }

    @Test
    void rejectsTextThatIsNotAStarsReport() {
        assertThatThrownBy(() -> new STARSReportParser().parse("Dear student, your tuition statement is ready."))
                .isInstanceOf(StarsParseException.class)
                .hasMessageContaining("doesn't look like a STARS report");
    }

    @Test
    void rejectsEmptyInput() {
        assertThatThrownBy(() -> new STARSReportParser().parse("   "))
                .isInstanceOf(StarsParseException.class);
    }

    @Test
    void rejectsAStarsReportWithNoCourseRows() {
        String noCourses = """
                STARS Report for Nobody
                PERTINENT DATA SECTION:
                PROGRAM: 2057    CATALOG YEAR: 20253
                BACHELOR OF SCIENCE
                """;

        assertThatThrownBy(() -> new STARSReportParser().parse(noCourses))
                .isInstanceOf(StarsParseException.class)
                .hasMessageContaining("no course rows");
    }

    @Test
    void mapsPendingGradeCodesToInProgress() {
        assertThat(STARSReportParser.statusFor("MG", null)).isEqualTo(CourseStatus.INPROGRESS);
        assertThat(STARSReportParser.statusFor("IN", null)).isEqualTo(CourseStatus.INPROGRESS);
        assertThat(STARSReportParser.statusFor("NS", null)).isEqualTo(CourseStatus.INPROGRESS);
        assertThat(STARSReportParser.statusFor("TR", null)).isEqualTo(CourseStatus.TRANSFERRED);
        assertThat(STARSReportParser.statusFor("A-", null)).isEqualTo(CourseStatus.COMPLETED);
    }

    @Test
    void readsTermsFromTheLastDigitOfTheTermCode() {
        assertThat(STARSReportParser.termFromCode("20271")).isEqualTo(Term.SPRING);
        assertThat(STARSReportParser.termFromCode("20272")).isEqualTo(Term.SUMMER);
        assertThat(STARSReportParser.termFromCode("20263")).isEqualTo(Term.FALL);
    }
}
