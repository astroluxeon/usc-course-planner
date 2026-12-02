package com.astroluxeon.usccourseplanner.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.model.MeetingTime;
import com.astroluxeon.usccourseplanner.model.Preferences;
import com.astroluxeon.usccourseplanner.model.RecordCourse;
import com.astroluxeon.usccourseplanner.model.Requirement;
import com.astroluxeon.usccourseplanner.model.Section;
import com.astroluxeon.usccourseplanner.model.Tag;
import com.astroluxeon.usccourseplanner.model.UnavailableTime;
import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.planner.MeetingSlot;
import com.astroluxeon.usccourseplanner.planner.PlanGenerator;
import com.astroluxeon.usccourseplanner.planner.PlanOptions;
import com.astroluxeon.usccourseplanner.planner.PlanningInput;
import com.astroluxeon.usccourseplanner.repository.AcademicRecordRepository;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.PreferencesRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DatabasePlanningInputSourceTest {

    private static final UUID USER = UUID.fromString("11111111-2222-3333-4444-555555555555");

    private final AcademicRecordRepository records = mock(AcademicRecordRepository.class);
    private final PreferencesRepository preferences = mock(PreferencesRepository.class);
    private final CourseRepository courses = mock(CourseRepository.class);
    private final DatabasePlanningInputSource source = new DatabasePlanningInputSource(records, preferences, courses);

    private Course csci104;
    private Course csci201;
    private Course arlt100;

    @BeforeEach
    void catalog() {
        csci104 = course("CSCI 104", 4);
        csci201 = course("CSCI 201", 4);
        csci201.getPrerequisites().add(csci104);
        addSection(csci201, 29930, SectionType.LECTURE, DayOfWeek.MONDAY, 10, 12);
        addSection(csci201, 29931, SectionType.LAB, DayOfWeek.WEDNESDAY, 14, 16);
        addSection(csci104, 30001, SectionType.LECTURE, DayOfWeek.TUESDAY, 9, 11);
        arlt100 = course("ARLT 100", 4);
        arlt100.getTags().add(new Tag("GE-A"));
        addSection(arlt100, 40001, SectionType.LECTURE, DayOfWeek.THURSDAY, 13, 15);

        Map<String, Course> byCode = List.of(csci104, csci201, arlt100).stream()
                .collect(Collectors.toMap(Course::getCode, Function.identity()));
        given(courses.findAllById(anyCollection())).willAnswer(inv -> ((Collection<String>) inv.getArgument(0))
                .stream().filter(byCode::containsKey).map(byCode::get).toList());
        given(courses.findByTags_Name("GE-A")).willReturn(List.of(arlt100));
    }

    @Test
    void mapsRecordRequirementsAndCatalog() {
        Requirement ge = new Requirement(RequirementType.GE, "GE-A: The Arts", 1, List.of());
        ge.setTag(new Tag("GE-A"));
        givenRecord(List.of(new RecordCourse("CSCI 103L", CourseStatus.COMPLETED),
                        new RecordCourse("MATH 125", CourseStatus.INPROGRESS)),
                List.of(new Requirement(RequirementType.MAJOR, "CS core", 1, List.of("CSCI 201")), ge));

        PlanningInput input = source.load(USER);

        assertThat(input.completedCourseIds()).containsExactly("CSCI 103L");
        assertThat(input.inProgressCourseIds()).containsExactly("MATH 125");
        assertThat(input.requirements()).hasSize(2);
        assertThat(input.requirements().get(1).optionCourseIds()).containsExactly("ARLT 100");
        assertThat(input.catalog()).containsOnlyKeys("CSCI 201", "CSCI 104", "ARLT 100");
        var c201 = input.catalog().get("CSCI 201");
        assertThat(c201.prerequisiteCourseIds()).containsExactly("CSCI 104");
        assertThat(c201.requirementTypes()).containsExactly(RequirementType.MAJOR);
        assertThat(c201.sections()).extracting(s -> s.sectionId()).containsExactlyInAnyOrder("29930", "29931");
        var lecture = c201.sections().stream().filter(s -> s.sectionId().equals("29930")).findFirst().orElseThrow();
        assertThat(lecture.termCode()).isEqualTo(20271);
        assertThat(lecture.meetings()).containsExactly(
                new MeetingSlot(Set.of(DayOfWeek.MONDAY), LocalTime.of(10, 0), LocalTime.of(12, 0)));
    }

    @Test
    void mapsPreferences() {
        givenRecord(List.of(), List.of());
        Preferences p = new Preferences(USER);
        p.replace(new BigDecimal("14.0"), new BigDecimal("16.0"), List.of(DayOfWeek.FRIDAY),
                List.of(new UnavailableTime(DayOfWeek.TUESDAY, LocalTime.of(8, 0), LocalTime.of(11, 0))),
                LocalTime.of(9, 0), LocalTime.of(17, 0), List.of("CSCI 201"), List.of("ARLT 100"), Instant.now());
        given(preferences.findById(USER)).willReturn(Optional.of(p));

        var prefs = source.load(USER).preferences();

        assertThat(prefs.effectiveMinUnits()).isEqualTo(14.0);
        assertThat(prefs.effectiveMaxUnits()).isEqualTo(16.0);
        assertThat(prefs.noClassesOn()).containsExactly(DayOfWeek.FRIDAY);
        assertThat(prefs.preferredStart()).isEqualTo(LocalTime.of(9, 0));
        assertThat(prefs.wantedCourseIds()).containsExactly("CSCI 201");
        assertThat(prefs.excludedCourseIds()).containsExactly("ARLT 100");
        assertThat(prefs.unavailableTimes()).containsExactly(
                new MeetingSlot(Set.of(DayOfWeek.TUESDAY), LocalTime.of(8, 0), LocalTime.of(11, 0)));
    }

    @Test
    void wantedCoursesAreLoadedEvenWithoutARequirement() {
        givenRecord(List.of(), List.of());
        Preferences p = new Preferences(USER);
        p.replace(null, null, List.of(), List.of(), null, null, List.of("CSCI 201"), List.of(), Instant.now());
        given(preferences.findById(USER)).willReturn(Optional.of(p));

        assertThat(source.load(USER).catalog()).containsKeys("CSCI 201", "CSCI 104");
    }

    @Test
    void noStarsRecordIsABadRequest() {
        given(records.findByUserId(USER)).willReturn(Optional.empty());

        assertThatThrownBy(() -> source.load(USER))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("STARS");
    }

    @Test
    void generatesAPlanFromDatabaseInput() {
        givenRecord(List.of(new RecordCourse("CSCI 104", CourseStatus.COMPLETED)),
                List.of(new Requirement(RequirementType.MAJOR, "CS core", 1, List.of("CSCI 201"))));

        var plan = new PlanGenerator().generate(source.load(USER), new PlanOptions(20271, 1));

        var term = plan.terms().get(0);
        assertThat(term.courses()).extracting(c -> c.courseId()).containsExactly("CSCI 201");
        assertThat(term.courses().get(0).sectionIds()).containsExactlyInAnyOrder("29930", "29931");
    }

    @Test
    void termCodes() {
        assertThat(DatabasePlanningInputSource.termCode(Term.SPRING, 2027)).isEqualTo(20271);
        assertThat(DatabasePlanningInputSource.termCode(Term.SUMMER, 2027)).isEqualTo(20272);
        assertThat(DatabasePlanningInputSource.termCode(Term.FALL, 2027)).isEqualTo(20273);
    }

    private void givenRecord(List<RecordCourse> taken, List<Requirement> required) {
        given(records.findByUserId(USER)).willReturn(Optional.of(new AcademicRecord("CS", null, taken, required)));
    }

    private static Course course(String code, int units) {
        Course c = new Course(code);
        c.setTitle(code);
        c.setUnits(units);
        return c;
    }

    private static void addSection(Course course, int id, SectionType type, DayOfWeek day, int startHour, int endHour) {
        Section s = new Section(id);
        s.setTerm(Term.SPRING);
        s.setYear(2027);
        s.setType(type);
        s.addMeetingTime(new MeetingTime(day, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0), null));
        course.addSection(s);
    }
}
