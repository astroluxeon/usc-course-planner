package com.astroluxeon.usccourseplanner.service;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static java.time.DayOfWeek.WEDNESDAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.astroluxeon.usccourseplanner.dto.preferences.NormalizedPreferences;
import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesRequest;
import com.astroluxeon.usccourseplanner.dto.preferences.TimeRangeDto;
import com.astroluxeon.usccourseplanner.exception.InvalidPreferencesException;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PreferencesNormalizerTest {

    private static TimeRangeDto range(DayOfWeek day, String start, String end) {
        return new TimeRangeDto(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    private static PreferencesRequest units(Double min, Double max) {
        return new PreferencesRequest(min, max, null, null, null, null, null, null);
    }

    private static PreferencesRequest unavailable(TimeRangeDto... ranges) {
        return new PreferencesRequest(null, null, null, List.of(ranges), null, null, null, null);
    }

    private static PreferencesRequest courses(List<String> preferred, List<String> excluded) {
        return new PreferencesRequest(null, null, null, null, null, null, preferred, excluded);
    }

    @Test
    void nullOrEmptyRequestMeansNoPreferences() {
        assertThat(PreferencesNormalizer.normalize(null)).isEqualTo(NormalizedPreferences.NONE);
        assertThat(PreferencesNormalizer.normalize(new PreferencesRequest(null, null, null, null, null, null, null, null)))
                .isEqualTo(NormalizedPreferences.NONE);
    }

    @Nested
    class Units {

        @Test
        void keepsBothLimitsWhenGiven() {
            NormalizedPreferences p = PreferencesNormalizer.normalize(units(12.0, 18.0));
            assertThat(p.minUnits()).isEqualTo(12.0);
            assertThat(p.maxUnits()).isEqualTo(18.0);
        }

        @Test
        void onlyMaxGivenDefaultsMinTo12() {
            NormalizedPreferences p = PreferencesNormalizer.normalize(units(null, 20.0));
            assertThat(p.minUnits()).isEqualTo(12.0);
            assertThat(p.maxUnits()).isEqualTo(20.0);
        }

        @Test
        void onlyMinGivenDefaultsMaxTo18() {
            NormalizedPreferences p = PreferencesNormalizer.normalize(units(14.0, null));
            assertThat(p.minUnits()).isEqualTo(14.0);
            assertThat(p.maxUnits()).isEqualTo(18.0);
        }

        @Test
        void defaultNeverOverridesWhatTheStudentEntered() {
            // A maximum of 10 is below the default minimum of 12, so the minimum follows it down.
            NormalizedPreferences low = PreferencesNormalizer.normalize(units(null, 10.0));
            assertThat(low.minUnits()).isEqualTo(10.0);
            assertThat(low.maxUnits()).isEqualTo(10.0);

            NormalizedPreferences high = PreferencesNormalizer.normalize(units(20.0, null));
            assertThat(high.minUnits()).isEqualTo(20.0);
            assertThat(high.maxUnits()).isEqualTo(20.0);
        }

        @Test
        void acceptsTheFloorAndCapExactly() {
            NormalizedPreferences p = PreferencesNormalizer.normalize(units(8.0, 22.0));
            assertThat(p.minUnits()).isEqualTo(8.0);
            assertThat(p.maxUnits()).isEqualTo(22.0);
        }

        @Test
        void acceptsHalfUnits() {
            assertThat(PreferencesNormalizer.normalize(units(12.5, 17.5)).minUnits()).isEqualTo(12.5);
        }

        @ParameterizedTest
        @CsvSource(nullValues = "null", value = {
                "7.5, null, Minimum units can't be below 8.",
                "null, 22.5, Maximum units can't be above 22.",
                "null, 6, Maximum units can't be below 8.",
                "23, null, Minimum units can't be above 22.",
                "18, 12, Minimum units (18) can't be more than maximum units (12).",
                "12.25, null, Minimum units can have at most one decimal place.",
        })
        void rejectsUnitsOutsideTheRules(Double min, Double max, String message) {
            assertThatThrownBy(() -> PreferencesNormalizer.normalize(units(min, max)))
                    .isInstanceOf(InvalidPreferencesException.class)
                    .hasMessage(message);
        }

        @Test
        void rejectsNotANumber() {
            assertThatThrownBy(() -> PreferencesNormalizer.normalize(units(Double.NaN, null)))
                    .isInstanceOf(InvalidPreferencesException.class)
                    .hasMessage("Minimum units must be a number.");
        }
    }

    @Nested
    class DaysOff {

        @Test
        void sortsAndRemovesDuplicates() {
            NormalizedPreferences p = PreferencesNormalizer.normalize(
                    new PreferencesRequest(null, null, List.of(FRIDAY, MONDAY, FRIDAY), null, null, null, null, null));
            assertThat(p.daysOff()).containsExactly(MONDAY, FRIDAY);
        }

        @Test
        void allowsFourWeekdaysAndWeekends() {
            List<DayOfWeek> days = List.of(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, SATURDAY, DayOfWeek.SUNDAY);
            NormalizedPreferences p = PreferencesNormalizer.normalize(
                    new PreferencesRequest(null, null, days, null, null, null, null, null));
            assertThat(p.daysOff()).hasSize(6);
        }

        @Test
        void rejectsBlockingEveryWeekday() {
            List<DayOfWeek> days = List.of(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY);
            assertThatThrownBy(() -> PreferencesNormalizer.normalize(
                    new PreferencesRequest(null, null, days, null, null, null, null, null)))
                    .isInstanceOf(InvalidPreferencesException.class)
                    .hasMessageContaining("every weekday");
        }

        @Test
        void rejectsANullDay() {
            List<DayOfWeek> days = new ArrayList<>();
            days.add(null);
            assertThatThrownBy(() -> PreferencesNormalizer.normalize(
                    new PreferencesRequest(null, null, days, null, null, null, null, null)))
                    .isInstanceOf(InvalidPreferencesException.class);
        }
    }

    @Nested
    class UnavailableTimes {

        @Test
        void sortsByDayThenStart() {
            NormalizedPreferences p = PreferencesNormalizer.normalize(unavailable(
                    range(THURSDAY, "15:00", "17:00"),
                    range(TUESDAY, "13:00", "14:00"),
                    range(TUESDAY, "08:00", "11:00")));
            assertThat(p.unavailableTimes()).containsExactly(
                    range(TUESDAY, "08:00", "11:00"),
                    range(TUESDAY, "13:00", "14:00"),
                    range(THURSDAY, "15:00", "17:00"));
        }

        @Test
        void mergesOverlappingAndTouchingRangesOnTheSameDay() {
            NormalizedPreferences p = PreferencesNormalizer.normalize(unavailable(
                    range(TUESDAY, "08:00", "10:00"),
                    range(TUESDAY, "09:30", "11:00"),
                    range(TUESDAY, "11:00", "12:00"),
                    range(TUESDAY, "09:00", "09:15")));
            assertThat(p.unavailableTimes()).containsExactly(range(TUESDAY, "08:00", "12:00"));
        }

        @Test
        void doesNotMergeTheSameTimeOnDifferentDays() {
            NormalizedPreferences p = PreferencesNormalizer.normalize(unavailable(
                    range(TUESDAY, "08:00", "10:00"),
                    range(THURSDAY, "08:00", "10:00")));
            assertThat(p.unavailableTimes()).hasSize(2);
        }

        @ParameterizedTest
        @ValueSource(strings = {"10:00", "09:00"})
        void rejectsRangesThatDoNotStartBeforeTheyEnd(String end) {
            assertThatThrownBy(() -> PreferencesNormalizer.normalize(unavailable(range(MONDAY, "10:00", end))))
                    .isInstanceOf(InvalidPreferencesException.class)
                    .hasMessage("Unavailable time on Monday must start before it ends.");
        }

        @Test
        void rejectsMissingFields() {
            assertThatThrownBy(() -> PreferencesNormalizer.normalize(
                    unavailable(new TimeRangeDto(null, LocalTime.NOON, LocalTime.MIDNIGHT))))
                    .isInstanceOf(InvalidPreferencesException.class)
                    .hasMessageContaining("needs a day, a start time and an end time");
        }

        @Test
        void rejectsTooMany() {
            TimeRangeDto[] ranges = IntStream.range(0, 51)
                    .mapToObj(i -> range(MONDAY, "08:00", "09:00"))
                    .toArray(TimeRangeDto[]::new);
            assertThatThrownBy(() -> PreferencesNormalizer.normalize(unavailable(ranges)))
                    .isInstanceOf(InvalidPreferencesException.class)
                    .hasMessageContaining("at most 50");
        }
    }

    @Nested
    class PreferredWindow {

        @Test
        void allowsOneSidedWindow() {
            NormalizedPreferences p = PreferencesNormalizer.normalize(
                    new PreferencesRequest(null, null, null, null, LocalTime.of(10, 0), null, null, null));
            assertThat(p.preferredStartTime()).isEqualTo(LocalTime.of(10, 0));
            assertThat(p.preferredEndTime()).isNull();
        }

        @Test
        void rejectsStartAfterEnd() {
            assertThatThrownBy(() -> PreferencesNormalizer.normalize(new PreferencesRequest(
                    null, null, null, null, LocalTime.of(17, 0), LocalTime.of(9, 0), null, null)))
                    .isInstanceOf(InvalidPreferencesException.class)
                    .hasMessage("Preferred start time must be before preferred end time.");
        }
    }

    @Nested
    class Courses {

        @ParameterizedTest
        @CsvSource({
                "CSCI 201, CSCI 201",
                "csci-201, CSCI 201",
                "'  csci   104l ', CSCI 104L",
                "WRIT150, WRIT 150",
                "math 225, MATH 225",
                // USC stacks its suffix letters, so one is not enough.
                "IR 101xgw, IR 101XGW",
                "phys-151Lg, PHYS 151LG",
                "musc200mgw, MUSC 200MGW",
                "ACCT 410x, ACCT 410X",
        })
        void normalizesToTheCatalogFormat(String raw, String expected) {
            assertThat(PreferencesNormalizer.courseId(raw)).isEqualTo(expected);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   ", "hello", "CSCI", "201", "CSCI 20", "CSCI 2011", "C 201", "CSCI 201LLLLL"})
        void rejectsThingsThatAreNotCourseIds(String raw) {
            assertThatThrownBy(() -> PreferencesNormalizer.courseId(raw))
                    .isInstanceOf(InvalidPreferencesException.class)
                    .hasMessageContaining("isn't a course id");
        }

        @Test
        void removesDuplicatesAfterNormalizingAndKeepsOrder() {
            NormalizedPreferences p = PreferencesNormalizer.normalize(
                    courses(List.of("MATH 225", "csci-310", "CSCI 310"), List.of("ee 450")));
            assertThat(p.preferredCourses()).containsExactly("MATH 225", "CSCI 310");
            assertThat(p.excludedCourses()).containsExactly("EE 450");
        }

        @Test
        void rejectsACourseThatIsBothPreferredAndExcluded() {
            assertThatThrownBy(() -> PreferencesNormalizer.normalize(
                    courses(List.of("CSCI 310"), List.of("csci-310"))))
                    .isInstanceOf(InvalidPreferencesException.class)
                    .hasMessage("CSCI 310 can't be both preferred and excluded.");
        }

        @Test
        void rejectsTooManyCourses() {
            List<String> many = IntStream.range(100, 126).mapToObj(i -> "CSCI " + i).toList();
            assertThatThrownBy(() -> PreferencesNormalizer.normalize(courses(many, null)))
                    .isInstanceOf(InvalidPreferencesException.class)
                    .hasMessage("You can list at most 25 preferred courses.");
        }

        @Test
        void listsAreNeverNull() {
            NormalizedPreferences p = PreferencesNormalizer.normalize(courses(null, Collections.emptyList()));
            assertThat(p.preferredCourses()).isEmpty();
            assertThat(p.excludedCourses()).isEmpty();
        }
    }
}
