package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.model.Plan;
import com.astroluxeon.usccourseplanner.model.Section;
import com.astroluxeon.usccourseplanner.model.User;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.PlanRepository;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import com.astroluxeon.usccourseplanner.repository.UserRepository;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogFile;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogFile.CourseEntry;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogFile.MeetingEntry;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogFile.SectionEntry;
import com.astroluxeon.usccourseplanner.service.catalog.CatalogImportException;
import com.astroluxeon.usccourseplanner.service.catalog.ImportResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Real transactions and Flyway constraints, including the existing-plan upgrade path. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:catalog_reconciliation;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=validate",
        "catalog.load-on-startup=false"
})
class CatalogReconciliationTest {
    @Autowired CourseDataService importer;
    @Autowired CourseRepository courses;
    @Autowired SectionRepository sections;
    @Autowired PlanRepository plans;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    TransactionTemplate tx;
    UUID userId;

    @BeforeEach
    void reset() {
        tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM plans");
            jdbc.update("DELETE FROM users");
            jdbc.update("DELETE FROM meeting_times");
            jdbc.update("DELETE FROM sections");
            jdbc.update("DELETE FROM course_prerequisites");
            jdbc.update("DELETE FROM course_tags");
            jdbc.update("DELETE FROM courses");
            jdbc.update("DELETE FROM tags");
            userId = users.saveAndFlush(new User("catalog-test@usc.edu", "{noop}test")).getId();
        });
    }

    private static CourseEntry course(String code, int... ids) {
        List<SectionEntry> offerings = Arrays.stream(ids).mapToObj(id -> new SectionEntry(
                id, "LECTURE", "Original instructor", 30,
                List.of(new MeetingEntry(List.of("MON"), "10:00", "11:00", "SAL 101")))).toList();
        return new CourseEntry(code, code + " title", 4, null, null, null, null, offerings);
    }

    private static CatalogFile file(CourseEntry... entries) {
        return new CatalogFile("SPRING", 2027, null, List.of(entries));
    }

    private Long savePlan(int... ids) {
        return tx.execute(status -> {
            Plan plan = new Plan(userId, "Saved plan", Term.SPRING, 2027);
            for (int id : ids) plan.addSection(sections.findById(id).orElseThrow());
            return plans.saveAndFlush(plan).getId();
        });
    }

    private void assertPlan(Long id, boolean needsReview, Integer... selected) {
        tx.executeWithoutResult(status -> {
            Plan plan = plans.findById(id).orElseThrow();
            assertThat(plan.isNeedsReview()).isEqualTo(needsReview);
            assertThat(plan.getSections()).extracting(Section::getId).containsExactlyInAnyOrder(selected);
        });
    }

    private void assertOwner(int id, String code) {
        tx.executeWithoutResult(status ->
                assertThat(sections.findById(id).orElseThrow().getCourse().getCode()).isEqualTo(code));
    }

    @Test
    void replacesAReassignedNumberBeforeTheOldOwnerAppearsAndPreservesOtherSelections() {
        importer.importCatalog(file(course("CSCI 103L", 29905), course("CSCI 201", 29930)));
        Long affected = savePlan(29905, 29930);
        Long unaffected = savePlan(29930);
        Long oldMeeting = jdbc.queryForObject("SELECT id FROM meeting_times WHERE section_id=29905", Long.class);

        CatalogFile replacement = file(course("CSCI 104L", 29905), course("CSCI 103L"), course("CSCI 201", 29930));
        ImportResult result = importer.importCatalog(replacement);

        assertOwner(29905, "CSCI 104L");
        assertPlan(affected, true, 29930);
        assertPlan(unaffected, false, 29930);
        assertThat(result.sectionsRemoved()).isEqualTo(1);
        assertThat(result.warnings()).anyMatch(w -> w.contains("Plan " + affected + " needs review"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM meeting_times WHERE id=?", Long.class, oldMeeting)).isZero();
        ImportResult repeated = importer.importCatalog(replacement);
        assertThat(repeated.sectionsRemoved()).isZero();
        assertThat(repeated.warnings()).isEmpty();
    }

    @Test
    void reconcilesRenumberedCancelledAndAddedSectionsWithoutGuessingAPlanReplacement() {
        importer.importCatalog(file(course("CSCI 201", 29930, 29931, 29932), course("CSCI 104L", 29910)));
        Long affected = savePlan(29930, 29931, 29932);
        Long unaffected = savePlan(29910);

        ImportResult result = importer.importCatalog(file(course("CSCI 201", 29932, 29940, 29941),
                course("CSCI 104L", 29910)));

        assertThat(result.sectionsRemoved()).isEqualTo(2);
        assertThat(sections.findById(29930)).isEmpty();
        assertThat(sections.findById(29931)).isEmpty();
        assertOwner(29940, "CSCI 201");
        assertOwner(29941, "CSCI 201");
        assertPlan(affected, true, 29932);
        assertPlan(unaffected, false, 29910);
    }

    @Test
    void changesMeetingsAndFlagsPlansButAnUnchangedRepeatKeepsMeetingRows() {
        importer.importCatalog(file(course("CSCI 201", 29930)));
        Long planId = savePlan(29930);
        CourseEntry original = course("CSCI 201", 29930);
        CourseEntry edited = new CourseEntry(original.code(), original.title(), 4, null, null, null, null,
                List.of(new SectionEntry(29930, "LECTURE", "Original instructor", 30,
                        List.of(new MeetingEntry(List.of("TUE"), "14:00", "15:00", "SAL 102")))));

        importer.importCatalog(file(edited));
        assertPlan(planId, true, 29930);
        tx.executeWithoutResult(status -> assertThat(sections.findById(29930).orElseThrow()
                .getMeetingTimes().getFirst().getStartTime()).isEqualTo(LocalTime.of(14, 0)));
        Long meetingId = jdbc.queryForObject("SELECT id FROM meeting_times WHERE section_id=29930", Long.class);
        assertThat(importer.importCatalog(file(edited)).warnings()).isEmpty();
        assertThat(jdbc.queryForObject("SELECT id FROM meeting_times WHERE section_id=29930", Long.class)).isEqualTo(meetingId);
    }

    @Test
    void onlyACompleteSnapshotCancelsOfferingsOfOmittedCoursesAndLeavesOtherTermsAlone() {
        importer.importCatalog(file(course("CSCI 201", 29930), course("CSCI 104L", 29910)));
        importer.importCatalog(new CatalogFile("FALL", 2026, null, List.of(course("CSCI 270", 27001))));
        Long planId = savePlan(29910);

        importer.importCatalog(file(course("CSCI 201", 29930)));
        assertPlan(planId, false, 29910);
        importer.importCatalog(new CatalogFile("SPRING", 2027, null, List.of(course("CSCI 201", 29930)), true));
        assertThat(sections.findById(29910)).isEmpty();
        assertThat(courses.findById("CSCI 104L")).isPresent();
        assertOwner(27001, "CSCI 270");
        assertPlan(planId, true);

        importer.importCatalog(new CatalogFile("SPRING", 2027, null, List.of(), true));
        assertThat(sections.findById(29930)).isEmpty();
        assertOwner(27001, "CSCI 270");
    }

    @Test
    void metadataOnlyUpdatesKeepOfferingsButAnExplicitEmptyListCancelsThem() {
        importer.importCatalog(file(course("CSCI 201", 29930)));
        Long planId = savePlan(29930);
        CourseEntry metadata = new CourseEntry("CSCI 201", "Updated title", 4, null, null, null, null, null);
        importer.importCatalog(file(metadata));
        assertOwner(29930, "CSCI 201");
        assertPlan(planId, false, 29930);
        importer.importCatalog(file(course("CSCI 201")));
        assertThat(sections.findById(29930)).isEmpty();
        assertPlan(planId, true);
    }

    @Test
    void rejectsDuplicateIncomingNumbersBeforeChangingExistingPlans() {
        importer.importCatalog(file(course("CSCI 103L", 29905)));
        Long planId = savePlan(29905);
        assertThatThrownBy(() -> importer.importCatalog(file(course("CSCI 104L", 29905), course("CSCI 201", 29905))))
                .isInstanceOf(CatalogImportException.class).hasMessageContaining("appears more than once");
        assertOwner(29905, "CSCI 103L");
        assertPlan(planId, false, 29905);
    }

    @Test
    void validatesLaterMeetingsBeforeRetiringAnyOffering() {
        importer.importCatalog(file(course("CSCI 103L", 29905)));
        Long planId = savePlan(29905);
        CourseEntry invalid = new CourseEntry("CSCI 201", "Title", 4, null, null, null, null,
                List.of(new SectionEntry(29930, "LECTURE", null, 30,
                        List.of(new MeetingEntry(List.of("MON"), "12:00", "11:00", null)))));
        assertThatThrownBy(() -> importer.importCatalog(file(course("CSCI 104L", 29905), invalid)))
                .isInstanceOf(CatalogImportException.class).hasMessageContaining("ends");
        assertOwner(29905, "CSCI 103L");
        assertPlan(planId, false, 29905);
    }

    @Test
    void rollsBackRetiredSectionsAndPlanChangesWhenALaterDatabaseWriteFails() {
        importer.importCatalog(file(course("CSCI 103L", 29905)));
        Long planId = savePlan(29905);
        Long oldMeeting = jdbc.queryForObject("SELECT id FROM meeting_times WHERE section_id=29905", Long.class);
        jdbc.execute("ALTER TABLE courses ADD CONSTRAINT ck_test_catalog_title CHECK (title <> 'Fail late')");
        try {
            CourseEntry replacement = course("CSCI 104L", 29905);
            CourseEntry invalid = new CourseEntry(replacement.code(), "Fail late", 4, null, null, null, null,
                    replacement.sections());
            assertThatThrownBy(() -> importer.importCatalog(file(invalid)))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbc.execute("ALTER TABLE courses DROP CONSTRAINT ck_test_catalog_title");
        }
        assertOwner(29905, "CSCI 103L");
        assertPlan(planId, false, 29905);
        assertThat(courses.findById("CSCI 104L")).isEmpty();
        assertThat(jdbc.queryForObject("SELECT id FROM meeting_times WHERE section_id=29905", Long.class)).isEqualTo(oldMeeting);
    }

    @Test
    void handlesSwappedNumbersAndReuseInAnotherTerm() {
        importer.importCatalog(file(course("CSCI 201", 29930), course("CSCI 104L", 29910)));
        Long planId = savePlan(29930, 29910);
        importer.importCatalog(file(course("CSCI 201", 29910), course("CSCI 104L", 29930)));
        assertOwner(29930, "CSCI 104L");
        assertOwner(29910, "CSCI 201");
        assertPlan(planId, true);

        Long reused = savePlan(29910);
        importer.importCatalog(new CatalogFile("FALL", 2027, null, List.of(course("CSCI 201", 29910))));
        assertPlan(reused, true);
        assertThat(sections.findById(29910).orElseThrow().getTerm()).isEqualTo(Term.FALL);
    }
}
