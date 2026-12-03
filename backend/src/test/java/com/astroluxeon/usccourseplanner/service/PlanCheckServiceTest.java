package com.astroluxeon.usccourseplanner.service;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static java.time.DayOfWeek.WEDNESDAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest;
import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest.Course;
import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest.Meeting;
import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest.Section;
import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckResponse;
import com.astroluxeon.usccourseplanner.dto.plan.PlanIssue;
import com.astroluxeon.usccourseplanner.dto.plan.PlanIssue.Kind;
import com.astroluxeon.usccourseplanner.dto.plan.PlanIssue.Severity;
import com.astroluxeon.usccourseplanner.dto.preferences.NormalizedPreferences;
import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesRequest;
import com.astroluxeon.usccourseplanner.dto.preferences.TimeRangeDto;
import com.astroluxeon.usccourseplanner.exception.InvalidPreferencesException;
import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PlanCheckServiceTest {

    private static Meeting meet(List<DayOfWeek> days, String start, String end) {
        return new Meeting(days, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static Section section(String id, Meeting... meetings) {
        return new Section(id, SectionType.LECTURE, List.of(meetings));
    }

    private static Course course(String id, double units, Section... sections) {
        return new Course(id, null, units, List.of(sections));
    }

    /** A 4-unit course with one lecture. */
    private static Course lecture(String courseId, String sectionId, List<DayOfWeek> days, String start, String end) {
        return course(courseId, 4, section(sectionId, meet(days, start, end)));
    }

    /** Four non-overlapping 4-unit courses (16 units) so unit warnings stay out of the way. */
    private static List<Course> withFiller(Course... courses) {
        List<Course> all = new ArrayList<>(List.of(courses));
        // Friday mornings and evenings, away from the times the tests use.
        String[][] slots = {{"07:00", "07:50"}, {"18:00", "18:50"}, {"19:00", "19:50"}, {"20:00", "20:50"}};
        for (int i = all.size(); i < 4; i++) {
            all.add(lecture("FILL 10" + i, "9000" + i, List.of(FRIDAY), slots[i][0], slots[i][1]));
        }
        return all;
    }

    private static NormalizedPreferences prefs(PreferencesRequest request) {
        return PreferencesNormalizer.normalize(request);
    }

    private static List<PlanIssue> issuesOf(PlanCheckResponse response, Kind kind) {
        return response.issues().stream().filter(i -> i.kind() == kind).toList();
    }

    @Nested
    class TimeConflicts {

        @Test
        void mwfAndMwOverlapIsReportedWithSharedDaysAndOverlapWindow() {
            // From the testing plan: MWF 11:00-11:50 vs MW 11:00-12:20.
            PlanCheckResponse r = PlanCheckService.check(withFiller(
                    lecture("CSCI 201", "29930", List.of(MONDAY, WEDNESDAY, FRIDAY), "11:00", "11:50"),
                    lecture("MATH 225", "40211", List.of(MONDAY, WEDNESDAY), "11:00", "12:20")),
                    NormalizedPreferences.NONE);

            assertThat(r.valid()).isFalse();
            List<PlanIssue> conflicts = issuesOf(r, Kind.TIME_CONFLICT);
            assertThat(conflicts).hasSize(1);
            PlanIssue c = conflicts.getFirst();
            assertThat(c.severity()).isEqualTo(Severity.ERROR);
            assertThat(c.courseIds()).containsExactly("CSCI 201", "MATH 225");
            assertThat(c.sectionIds()).containsExactly("29930", "40211");
            assertThat(c.days()).containsExactly(MONDAY, WEDNESDAY);
            assertThat(c.start()).isEqualTo(LocalTime.of(11, 0));
            assertThat(c.end()).isEqualTo(LocalTime.of(11, 50));
            assertThat(c.message()).isEqualTo(
                    "CSCI 201 (29930) and MATH 225 (40211) overlap on Mon/Wed 11:00 AM-11:50 AM.");
        }

        @Test
        void backToBackClassesDoNotConflict() {
            PlanCheckResponse r = PlanCheckService.check(withFiller(
                    lecture("CSCI 201", "1", List.of(MONDAY), "10:00", "10:50"),
                    lecture("MATH 225", "2", List.of(MONDAY), "10:50", "11:40")),
                    NormalizedPreferences.NONE);
            assertThat(r.valid()).isTrue();
            assertThat(r.issues()).isEmpty();
        }

        @Test
        void sameTimeOnDifferentDaysDoesNotConflict() {
            // Tuesday and Thursday are separate days (testing plan: "TTh" must not be read as one day).
            PlanCheckResponse r = PlanCheckService.check(withFiller(
                    lecture("CSCI 201", "1", List.of(TUESDAY), "14:00", "15:50"),
                    lecture("MATH 225", "2", List.of(THURSDAY), "14:00", "15:50")),
                    NormalizedPreferences.NONE);
            assertThat(issuesOf(r, Kind.TIME_CONFLICT)).isEmpty();
        }

        @Test
        void tbaMeetingsNeverConflict() {
            Course tba = course("CSCI 499", 4, section("3", new Meeting(List.of(), null, null)));
            Course noTimes = course("CSCI 498", 4, section("4", new Meeting(List.of(MONDAY), null, null)));
            PlanCheckResponse r = PlanCheckService.check(withFiller(
                    lecture("CSCI 201", "1", List.of(MONDAY), "10:00", "10:50"), tba, noTimes),
                    NormalizedPreferences.NONE);
            assertThat(issuesOf(r, Kind.TIME_CONFLICT)).isEmpty();
        }

        @Test
        void lectureAndDiscussionOfTheSameCourseCanConflict() {
            Course csci = course("CSCI 104L", 4,
                    section("30001", meet(List.of(TUESDAY, THURSDAY), "12:30", "13:50")),
                    new Section("30010", SectionType.DISCUSSION, List.of(meet(List.of(THURSDAY), "13:00", "13:50"))));
            PlanCheckResponse r = PlanCheckService.check(withFiller(csci), NormalizedPreferences.NONE);

            List<PlanIssue> conflicts = issuesOf(r, Kind.TIME_CONFLICT);
            assertThat(conflicts).hasSize(1);
            assertThat(conflicts.getFirst().courseIds()).containsExactly("CSCI 104L");
            assertThat(conflicts.getFirst().days()).containsExactly(THURSDAY);
        }

        @Test
        void aSectionWithTwoMeetingPatternsIsCheckedOnEach() {
            // From the testing plan: one section meeting MW 11:00-12:20 and F 10:00-10:50.
            Course math = course("MATH 225", 4, section("40211",
                    meet(List.of(MONDAY, WEDNESDAY), "11:00", "12:20"),
                    meet(List.of(FRIDAY), "10:00", "10:50")));
            Course writ = lecture("WRIT 150", "64001", List.of(FRIDAY), "10:30", "11:20");
            PlanCheckResponse r = PlanCheckService.check(List.of(math, writ,
                    lecture("CSCI 201", "1", List.of(TUESDAY), "08:00", "09:00"),
                    lecture("CSCI 270", "2", List.of(TUESDAY), "09:00", "10:00")), NormalizedPreferences.NONE);

            List<PlanIssue> conflicts = issuesOf(r, Kind.TIME_CONFLICT);
            assertThat(conflicts).hasSize(1);
            assertThat(conflicts.getFirst().days()).containsExactly(FRIDAY);
            assertThat(conflicts.getFirst().start()).isEqualTo(LocalTime.of(10, 30));
        }

        @Test
        void threeWayClashReportsEachPair() {
            PlanCheckResponse r = PlanCheckService.check(withFiller(
                    lecture("A 101", "1", List.of(MONDAY), "10:00", "11:00"),
                    lecture("B 101", "2", List.of(MONDAY), "10:30", "11:30"),
                    lecture("C 101", "3", List.of(MONDAY), "10:45", "12:00")),
                    NormalizedPreferences.NONE);
            assertThat(issuesOf(r, Kind.TIME_CONFLICT)).hasSize(3);
        }

        @Test
        void rejectsAMeetingThatEndsBeforeItStarts() {
            List<Course> bad = List.of(lecture("CSCI 201", "1", List.of(MONDAY), "12:00", "11:00"));
            assertThatThrownBy(() -> PlanCheckService.check(bad, NormalizedPreferences.NONE))
                    .isInstanceOf(InvalidPreferencesException.class)
                    .hasMessageContaining("ends before it starts");
        }
    }

    @Nested
    class Units {

        @ParameterizedTest
        @CsvSource({
                // From the testing plan: 11, 12, 18 and 19 units against a 12-18 limit.
                "11, BELOW_MIN_UNITS",
                "12, ",
                "18, ",
                "19, ABOVE_MAX_UNITS",
        })
        void checksTheUnitLimits(double units, Kind expected) {
            List<Course> plan = List.of(course("CSCI 201", units, section("1", meet(List.of(MONDAY), "10:00", "11:00"))));
            PlanCheckResponse r = PlanCheckService.check(plan, prefs(
                    new PreferencesRequest(12.0, 18.0, null, null, null, null, null, null)));

            assertThat(r.totalUnits()).isEqualTo(units);
            if (expected == null) {
                assertThat(r.issues()).isEmpty();
            } else {
                assertThat(r.issues()).extracting(PlanIssue::kind).containsExactly(expected);
                assertThat(r.issues().getFirst().severity()).isEqualTo(Severity.WARNING);
            }
            assertThat(r.valid()).isTrue(); // unit limits are warnings, not errors
        }

        @Test
        void usesDefaultLimitsWhenNoPreferences() {
            PlanCheckResponse r = PlanCheckService.check(List.of(course("CSCI 201", 4)), NormalizedPreferences.NONE);
            assertThat(r.minUnits()).isEqualTo(12);
            assertThat(r.maxUnits()).isEqualTo(18);
            assertThat(r.issues()).extracting(PlanIssue::message)
                    .containsExactly("This term has 4 units, below your minimum of 12.");
        }

        @Test
        void addsHalfUnits() {
            PlanCheckResponse r = PlanCheckService.check(
                    List.of(course("A 101", 4), course("B 101", 4), course("C 101", 4), course("D 101", 0.5)),
                    NormalizedPreferences.NONE);
            assertThat(r.totalUnits()).isEqualTo(12.5);
        }

        @Test
        void emptyPlanIsBelowMinimumButHasNoErrors() {
            PlanCheckResponse r = PlanCheckService.check(List.of(), NormalizedPreferences.NONE);
            assertThat(r.valid()).isTrue();
            assertThat(r.issues()).extracting(PlanIssue::kind).containsExactly(Kind.BELOW_MIN_UNITS);
        }
    }

    @Nested
    class Preferences {

        @Test
        void sectionDuringAnUnavailableTimeIsAnError() {
            NormalizedPreferences p = prefs(new PreferencesRequest(null, null, null, List.of(
                    new TimeRangeDto(TUESDAY, LocalTime.of(8, 0), LocalTime.of(11, 0)),
                    new TimeRangeDto(THURSDAY, LocalTime.of(8, 0), LocalTime.of(11, 0))),
                    null, null, null, null));
            PlanCheckResponse r = PlanCheckService.check(withFiller(
                    lecture("CSCI 170", "29920", List.of(TUESDAY, THURSDAY), "09:30", "10:50")), p);

            assertThat(r.valid()).isFalse();
            List<PlanIssue> hits = issuesOf(r, Kind.UNAVAILABLE_TIME);
            assertThat(hits).hasSize(1); // one issue for the Tue/Thu pair, not one per day
            assertThat(hits.getFirst().days()).containsExactly(TUESDAY, THURSDAY);
            assertThat(hits.getFirst().start()).isEqualTo(LocalTime.of(9, 30));
            assertThat(hits.getFirst().end()).isEqualTo(LocalTime.of(10, 50));
            assertThat(hits.getFirst().message()).isEqualTo(
                    "CSCI 170 (29920) meets during your unavailable time on Tue/Thu 8:00 AM-11:00 AM.");
        }

        @Test
        void classEndingWhenTheUnavailableTimeStartsIsFine() {
            NormalizedPreferences p = prefs(new PreferencesRequest(null, null, null, List.of(
                    new TimeRangeDto(MONDAY, LocalTime.of(11, 0), LocalTime.of(12, 0))), null, null, null, null));
            PlanCheckResponse r = PlanCheckService.check(withFiller(
                    lecture("CSCI 201", "1", List.of(MONDAY), "10:00", "11:00")), p);
            assertThat(issuesOf(r, Kind.UNAVAILABLE_TIME)).isEmpty();
        }

        @Test
        void sectionOnADayOffIsAWarning() {
            NormalizedPreferences p = prefs(new PreferencesRequest(null, null, List.of(FRIDAY), null, null, null, null, null));
            PlanCheckResponse r = PlanCheckService.check(List.of(
                    lecture("MATH 225", "40211", List.of(MONDAY, WEDNESDAY, FRIDAY), "11:00", "11:50"),
                    lecture("A 101", "1", List.of(MONDAY), "08:00", "09:00"),
                    lecture("B 101", "2", List.of(TUESDAY), "08:00", "09:00")), p);

            List<PlanIssue> dayOff = issuesOf(r, Kind.DAY_OFF);
            assertThat(dayOff).hasSize(1);
            assertThat(dayOff.getFirst().severity()).isEqualTo(Severity.WARNING);
            assertThat(dayOff.getFirst().days()).containsExactly(FRIDAY);
            assertThat(dayOff.getFirst().message()).isEqualTo(
                    "MATH 225 (40211) meets on Fri, which you wanted to keep free.");
        }

        @Test
        void sectionOutsidePreferredHoursIsAWarning() {
            NormalizedPreferences p = prefs(new PreferencesRequest(null, null, null, null,
                    LocalTime.of(10, 0), LocalTime.of(16, 0), null, null));
            PlanCheckResponse r = PlanCheckService.check(List.of(
                    lecture("WRIT 150", "64001", List.of(MONDAY, WEDNESDAY), "08:00", "09:50"),
                    lecture("CSCI 310", "29950", List.of(MONDAY, WEDNESDAY), "16:00", "17:50"),
                    lecture("CSCI 201", "29930", List.of(TUESDAY, THURSDAY), "14:00", "15:50")), p);

            assertThat(issuesOf(r, Kind.OUTSIDE_PREFERRED_HOURS))
                    .extracting(i -> i.courseIds().getFirst())
                    .containsExactlyInAnyOrder("WRIT 150", "CSCI 310");
        }

        @Test
        void excludedCourseIsMatchedAfterNormalizing() {
            NormalizedPreferences p = prefs(new PreferencesRequest(null, null, null, null, null, null, null,
                    List.of("EE 450")));
            PlanCheckResponse r = PlanCheckService.check(withFiller(course("ee-450", 4)), p);
            assertThat(issuesOf(r, Kind.EXCLUDED_COURSE))
                    .extracting(PlanIssue::courseIds)
                    .containsExactly(List.of("EE 450"));
        }

        @Test
        void duplicateCourseIsAnError() {
            PlanCheckResponse r = PlanCheckService.check(withFiller(course("CSCI 201", 4), course("csci-201", 4)),
                    NormalizedPreferences.NONE);
            assertThat(r.valid()).isFalse();
            assertThat(issuesOf(r, Kind.DUPLICATE_COURSE)).hasSize(1);
        }

        @Test
        void errorsComeBeforeWarnings() {
            NormalizedPreferences p = prefs(new PreferencesRequest(null, null, List.of(MONDAY), null, null, null, null, null));
            PlanCheckResponse r = PlanCheckService.check(List.of(
                    lecture("A 101", "1", List.of(MONDAY), "10:00", "11:00"),
                    lecture("B 101", "2", List.of(MONDAY), "10:30", "11:30")), p);
            assertThat(r.issues()).extracting(PlanIssue::severity)
                    .containsExactly(Severity.ERROR, Severity.WARNING, Severity.WARNING, Severity.WARNING);
        }
    }

    @Nested
    class WhichPreferences {

        private final PreferencesService preferencesService = mock(PreferencesService.class);
        private final PlanCatalogResolver resolver = mock(PlanCatalogResolver.class);
        private final PlanCheckService service = new PlanCheckService(preferencesService, resolver,
                org.mockito.Mockito.mock(PlanAcademicCheckService.class), org.mockito.Mockito.mock(PlanSectionCheckService.class),
                org.mockito.Mockito.mock(PublishedTermService.class));
        private final UUID userId = UUID.randomUUID();
        private final List<Course> plan = List.of(lecture("CSCI 201", "1", List.of(FRIDAY), "10:00", "11:00"));

        @BeforeEach
        void catalogLeavesCompleteCoursesAlone() {
            when(resolver.resolve(any())).thenAnswer(inv -> inv.getArgument(0));
        }

        @Test
        void resolvesFromTheCatalogBeforeChecking() {
            service.check(new PlanCheckRequest(plan, null), null);
            verify(resolver).resolve(plan);
        }

        @Test
        void preferencesInTheRequestWin() {
            PlanCheckResponse r = service.check(new PlanCheckRequest(plan,
                    new PreferencesRequest(null, null, List.of(FRIDAY), null, null, null, null, null)), userId);
            assertThat(issuesOf(r, Kind.DAY_OFF)).hasSize(1);
            verifyNoInteractions(preferencesService);
        }

        @Test
        void signedInStudentWithoutPreferencesInRequestUsesSavedOnes() {
            when(preferencesService.effectivePreferences(userId)).thenReturn(
                    prefs(new PreferencesRequest(null, null, List.of(FRIDAY), null, null, null, null, null)));
            PlanCheckResponse r = service.check(new PlanCheckRequest(plan, null), userId);
            assertThat(issuesOf(r, Kind.DAY_OFF)).hasSize(1);
            verify(preferencesService).effectivePreferences(userId);
        }

        @Test
        void anonymousRequestWithoutPreferencesUsesDefaults() {
            PlanCheckResponse r = service.check(new PlanCheckRequest(plan, null), null);
            assertThat(issuesOf(r, Kind.DAY_OFF)).isEmpty();
            assertThat(r.maxUnits()).isEqualTo(18);
            verifyNoInteractions(preferencesService);
        }
    }
}
