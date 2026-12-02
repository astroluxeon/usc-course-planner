package com.astroluxeon.usccourseplanner.planner;

import static com.astroluxeon.usccourseplanner.planner.Fixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SectionFitterTest {

    private final SectionFitter fitter = new SectionFitter();
    private final PlanningPreferences none = PlanningPreferences.defaults();

    @Test
    void unavailableTimesAreNeverRelaxedIntoAnUnattendableSchedule() {
        var course = course("A", 4, Set.of(), List.of(lecture("A", "a1", "M", "09:00", "10:00")));
        var prefs = new PlanningPreferences(null, null, null, null, null, null, null,
                Set.of(slot("M", "08:00", "11:00")));
        var result = fitter.fit(List.of(course), SPRING_2027, prefs);
        assertFalse(result.sectionIdsByCourse().containsKey("A"));
        assertEquals(PlanWarning.Kind.NO_CONFLICT_FREE_SECTIONS, result.warnings().getFirst().kind());
    }

    @Test
    void overlappingMeetingsConflict() {
        assertTrue(slot("MWF", "11:00", "11:50").overlaps(slot("MW", "11:00", "12:20")));
        assertFalse(slot("TH", "11:00", "12:20").overlaps(slot("MW", "11:00", "12:20")));
        assertFalse(slot("MW", "10:00", "11:00").overlaps(slot("MW", "11:00", "12:00"))); // back to back is fine
        assertFalse(new MeetingSlot(Set.of(), null, null).overlaps(slot("MW", "11:00", "12:00"))); // TBA
    }

    @Test
    void picksTheSectionThatAvoidsAConflict() {
        var a = course("A", 4, Set.of(), List.of(lecture("A", "a1", "MW", "11:00", "12:20")));
        var b = course("B", 4, Set.of(), List.of(
                lecture("B", "b1", "MWF", "11:00", "11:50"),
                lecture("B", "b2", "TH", "11:00", "12:20")));
        var result = fitter.fit(List.of(a, b), SPRING_2027, none);

        assertEquals(List.of("a1"), result.sectionIdsByCourse().get("A"));
        assertEquals(List.of("b2"), result.sectionIdsByCourse().get("B"));
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    void lectureAndLabArePickedTogether() {
        var c = course("C", 4, Set.of(), List.of(
                lecture("C", "lec", "MW", "10:00", "11:50"),
                section("C", "lab1", SectionType.LAB, "MW", "11:00", "12:00"),   // clashes with its own lecture
                section("C", "lab2", SectionType.LAB, "F", "10:00", "11:50")));
        var result = fitter.fit(List.of(c), SPRING_2027, none);

        assertEquals(List.of("lec", "lab2"), result.sectionIdsByCourse().get("C"));
    }

    @Test
    void blockedDayIsAvoidedWhenPossible() {
        var prefs = new PlanningPreferences(null, null, Set.of(DayOfWeek.FRIDAY), null, null, null, null, null);
        var c = course("C", 4, Set.of(), List.of(
                lecture("C", "fri", "MWF", "09:00", "09:50"),
                lecture("C", "tth", "TH", "09:00", "10:20")));
        var result = fitter.fit(List.of(c), SPRING_2027, prefs);

        assertEquals(List.of("tth"), result.sectionIdsByCourse().get("C"));
    }

    @Test
    void unavailableTimeIsAvoidedWhenPossible() {
        var blocked = new MeetingSlot(Set.of(DayOfWeek.TUESDAY), LocalTime.of(8, 0), LocalTime.of(11, 0));
        var prefs = new PlanningPreferences(null, null, null, null, null, null, null, Set.of(blocked));
        var c = course("C", 4, Set.of(), List.of(
                lecture("C", "tth", "TH", "09:00", "10:20"),
                lecture("C", "mw", "MW", "09:00", "10:20")));
        var result = fitter.fit(List.of(c), SPRING_2027, prefs);

        assertEquals(List.of("mw"), result.sectionIdsByCourse().get("C"));
    }

    @Test
    void preferencesAreRelaxedWithWarningWhenNothingFits() {
        var prefs = new PlanningPreferences(null, null, null, LocalTime.of(10, 0), LocalTime.of(16, 0), null, null, null);
        var c = course("C", 4, Set.of(), List.of(lecture("C", "early", "MW", "08:00", "09:20")));
        var result = fitter.fit(List.of(c), SPRING_2027, prefs);

        assertEquals(List.of("early"), result.sectionIdsByCourse().get("C"));
        assertEquals(PlanWarning.Kind.PREFERENCES_RELAXED, result.warnings().get(0).kind());
    }

    @Test
    void unavoidableConflictLeavesOneCourseWithoutSectionsAndWarns() {
        var a = course("A", 4, Set.of(), List.of(lecture("A", "a1", "MW", "11:00", "12:20")));
        var b = course("B", 4, Set.of(), List.of(lecture("B", "b1", "MW", "12:00", "13:20")));
        var result = fitter.fit(List.of(a, b), SPRING_2027, none);

        assertEquals(1, result.sectionIdsByCourse().size());
        assertEquals(PlanWarning.Kind.NO_CONFLICT_FREE_SECTIONS, result.warnings().get(0).kind());
    }

    @Test
    void coursesWithoutSectionsInThisTermAreMarkedTentative() {
        var future = course("F", 4, Set.of(), List.of(
                new CourseSection("x", "F", FALL_2027, SectionType.LECTURE, List.of(), "Staff")));
        var result = fitter.fit(List.of(future), SPRING_2027, none);

        assertTrue(result.sectionIdsByCourse().isEmpty());
        assertEquals(PlanWarning.Kind.SECTION_DATA_UNAVAILABLE, result.warnings().getFirst().kind());
    }
}
