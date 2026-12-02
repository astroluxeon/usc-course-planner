package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import com.astroluxeon.usccourseplanner.model.Course;
import com.astroluxeon.usccourseplanner.model.MeetingTime;
import com.astroluxeon.usccourseplanner.model.RecordCourse;
import com.astroluxeon.usccourseplanner.model.Requirement;
import com.astroluxeon.usccourseplanner.model.Section;
import com.astroluxeon.usccourseplanner.model.Tag;
import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.PlanRepository;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import com.astroluxeon.usccourseplanner.repository.TagRepository;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogFile;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogImportException;
import com.astroluxeon.usccourseplanner.service.catalog.ImportResult;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Runs against an in-memory H2 database (test scope only), no MySQL needed. */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
class CourseDataServiceTest {

    /**
     * Keep this catalog slice focused on the repositories used by the importer.
     */
    @TestConfiguration
    @EnableJpaRepositories(
            basePackageClasses = CourseRepository.class,
            includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                    classes = {CourseRepository.class, SectionRepository.class, TagRepository.class, PlanRepository.class}))
    static class CatalogRepositoriesOnly {}

    @Autowired CourseRepository courses;
    @Autowired SectionRepository sections;
    @Autowired TagRepository tags;
    @Autowired PlanRepository plans;
    @Autowired EntityManager em;

    CourseDataService service;
    final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        service = new CourseDataService(courses, sections, tags, plans, mapper);
    }

    private CatalogFile sampleFile() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/catalog/catalog.json")) {
            return mapper.readValue(in, CatalogFile.class);
        }
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void loadsSampleCatalog() throws Exception {
        ImportResult result;
        try (InputStream in = getClass().getResourceAsStream("/catalog/catalog.json")) {
            result = service.importCatalog(in);
        }
        flushAndClear();

        assertThat(result.coursesCreated()).isEqualTo(7);
        assertThat(result.warnings()).isEmpty();

        Course c201 = courses.findById("CSCI 201").orElseThrow();
        assertThat(c201.getUnits()).isEqualTo(4);
        assertThat(c201.getPrerequisites()).extracting(Course::getCode).containsExactly("CSCI 104L");
        assertThat(c201.getTags()).extracting(Tag::getName).containsExactly("CS-CORE");

        Section lecture = sections.findById(29901).orElseThrow();
        assertThat(lecture.getType()).isEqualTo(SectionType.LECTURE);
        assertThat(lecture.getTerm()).isEqualTo(Term.SPRING);
        assertThat(lecture.getYear()).isEqualTo(2027);
        assertThat(lecture.getMeetingTimes()).extracting(MeetingTime::getDayOfWeek)
                .containsExactlyInAnyOrder(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY);

        assertThat(courses.findByTags_Name("CS-CORE")).hasSize(5);
        assertThat(sections.findByCourse_CodeAndTermAndYear("CSCI 104L", Term.SPRING, 2027)).hasSize(2);
    }

    @Test
    void importedPrerequisitesSupportAcademicProgressPlanning() throws Exception {
        service.importCatalog(sampleFile());
        flushAndClear();

        var prerequisites = courses.findAll().stream().collect(Collectors.toMap(
                Course::getCode,
                course -> course.getPrerequisites().stream().map(Course::getCode).toList()));
        var record = new AcademicRecord("Computer Science", null,
                List.of(new RecordCourse("CSCI 104L", CourseStatus.COMPLETED),
                        new RecordCourse("CSCI 170", CourseStatus.TRANSFERRED),
                        new RecordCourse("CSCI 201", CourseStatus.INPROGRESS)),
                List.of(new Requirement(RequirementType.MAJOR, "Upper division", 1,
                        List.of("CSCI 201", "CSCI 270", "CSCI 310"))));
        var progress = new AcademicProgressService(new PrerequisiteService());

        assertThat(progress.getEligibleRequiredCourseIds(record, prerequisites))
                .containsExactlyInAnyOrder("CSCI 270", "CSCI 310");
        assertThat(progress.getEligibleRequiredCourseIds(record, prerequisites, false))
                .containsExactly("CSCI 270");
        assertThat(record.getInProgressCourseIds()).containsExactly("CSCI 201");
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        try (InputStream in = new ByteArrayInputStream("{".getBytes(StandardCharsets.UTF_8))) {
            assertThatThrownBy(() -> service.importCatalog(in))
                    .isInstanceOf(CatalogImportException.class)
                    .hasMessageContaining("not valid JSON");
        }
    }

    @Test
    void importingTwiceChangesNothing() throws Exception {
        service.importCatalog(sampleFile());
        flushAndClear();
        long courseCount = courses.count();
        long sectionCount = sections.count();

        ImportResult second = service.importCatalog(sampleFile());
        flushAndClear();

        assertThat(second.coursesCreated()).isZero();
        assertThat(second.coursesUpdated()).isEqualTo(7);
        assertThat(courses.count()).isEqualTo(courseCount);
        assertThat(sections.count()).isEqualTo(sectionCount);
    }

    @Test
    void updatesChangedFieldsAndRemovesDroppedSections() throws Exception {
        service.importCatalog(sampleFile());
        flushAndClear();

        CatalogFile original = sampleFile();
        List<CatalogFile.CourseEntry> edited = new ArrayList<>();
        for (CatalogFile.CourseEntry c : original.courses()) {
            if (c.code().equals("CSCI 104L")) {
                // rename the course and drop its second section (29911)
                edited.add(new CatalogFile.CourseEntry(c.code(), "Data Structures (renamed)", c.units(),
                        c.department(), c.description(), c.tags(), c.prerequisites(),
                        c.sections().subList(0, 1)));
            } else {
                edited.add(c);
            }
        }
        ImportResult result = service.importCatalog(
                new CatalogFile(original.term(), original.year(), original.tags(), edited));
        flushAndClear();

        assertThat(result.sectionsRemoved()).isEqualTo(1);
        assertThat(courses.findById("CSCI 104L").orElseThrow().getTitle()).isEqualTo("Data Structures (renamed)");
        assertThat(sections.findById(29911)).isEmpty();
        assertThat(sections.findById(29910)).isPresent();
    }

    @Test
    void unknownPrerequisiteIsAWarningNotAFailure() {
        var course = new CatalogFile.CourseEntry("csci-350", "Operating Systems", 4, null, null,
                List.of("cs upper"), List.of("CSCI 356"), List.of());
        ImportResult result = service.importCatalog(new CatalogFile("spring", 2027, null, List.of(course)));
        flushAndClear();

        assertThat(result.warnings()).hasSize(1);
        assertThat(result.warnings().get(0)).contains("CSCI 356");
        Course saved = courses.findById("CSCI 350").orElseThrow(); // code got cleaned up
        assertThat(saved.getDepartment()).isEqualTo("CSCI");
        assertThat(saved.getTags()).extracting(Tag::getName).containsExactly("CS-UPPER");
    }

    @Test
    void badDataIsRejected() {
        var meeting = new CatalogFile.MeetingEntry(List.of("MON"), "11:00", "10:00", null);
        var section = new CatalogFile.SectionEntry(12345, "LEC", null, null, List.of(meeting));
        var course = new CatalogFile.CourseEntry("CSCI 201", "PSD", 4, null, null, null, null, List.of(section));

        assertThatThrownBy(() -> service.importCatalog(new CatalogFile("SPRING", 2027, null, List.of(course))))
                .isInstanceOf(CatalogImportException.class)
                .hasMessageContaining("ends");

        assertThatThrownBy(() -> service.importCatalog(new CatalogFile("WINTER", 2027, null, List.of())))
                .isInstanceOf(CatalogImportException.class)
                .hasMessageContaining("term");
    }

    @Test
    void meetingOverlapCheck() {
        var a = new MeetingTime(DayOfWeek.MONDAY, LocalTime.of(10, 0), LocalTime.of(11, 50), null);
        var b = new MeetingTime(DayOfWeek.MONDAY, LocalTime.of(11, 0), LocalTime.of(12, 0), null);
        var c = new MeetingTime(DayOfWeek.MONDAY, LocalTime.of(11, 50), LocalTime.of(13, 0), null);
        var d = new MeetingTime(DayOfWeek.TUESDAY, LocalTime.of(10, 0), LocalTime.of(11, 50), null);
        assertThat(a.overlaps(b)).isTrue();
        assertThat(a.overlaps(c)).isFalse(); // back-to-back is fine
        assertThat(a.overlaps(d)).isFalse();
    }
}
