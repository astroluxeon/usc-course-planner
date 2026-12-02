package com.astroluxeon.usccourseplanner.db;

import com.astroluxeon.usccourseplanner.model.*;
import com.astroluxeon.usccourseplanner.model.enums.CoursePreference;
import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Component tests for the database layer (Testing Plan: "Database and Shared Setup").
 * Each test gets a fresh in-memory H2 database built from the entities, so no MySQL is needed.
 * MySqlSchemaTest covers the real migration and MySQL-only constraints (CHECK, ON DELETE CASCADE).
 */
class EntityPersistenceTest {

    static final UUID ALICE = UUID.fromString("11111111-1111-4111-8111-111111111111");
    static final UUID BOB = UUID.fromString("22222222-2222-4222-8222-222222222222");
    static final Instant NOW = Instant.parse("2027-01-10T18:30:00Z");

    SessionFactory db;

    @BeforeEach
    void setUp() {
        db = HibernateTestSupport.inMemoryH2();
        db.inTransaction(s -> {
            Tag writing = new Tag("GE-WRITING");
            s.persist(writing);

            Course c201 = course("CSCI 201", "Principles of Software Development", 4);
            Section lec201 = section(29930, Term.SPRING, 2027, SectionType.LECTURE);
            lec201.addMeetingTime(new MeetingTime(DayOfWeek.TUESDAY, LocalTime.of(14, 0), LocalTime.of(15, 50), "SGM 101"));
            c201.addSection(lec201);
            s.persist(c201);

            Course writ = course("WRIT 150", "Writing and Critical Reasoning", 4);
            writ.getTags().add(writing);
            writ.addSection(section(64001, Term.SPRING, 2027, SectionType.LECTURE));
            s.persist(writ);

            Course c103 = course("CSCI 103L", "Introduction to Programming", 4);
            c103.addSection(section(29901, Term.SPRING, 2027, SectionType.LECTURE));
            c103.addSection(section(29905, Term.SPRING, 2027, SectionType.LAB));
            s.persist(c103);
        });
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    // ---- Preferences (entity from Person 8's branch) ----

    private static void save(Preferences p, int min, int max, Instant now) {
        p.replace(BigDecimal.valueOf(min), BigDecimal.valueOf(max), List.of(), List.of(),
                null, null, List.of(), List.of(), now);
    }

    @Test
    void preferencesUpdateMaxUnits_otherUsersUnchanged() {
        db.inTransaction(s -> {
            Preferences alice = new Preferences(ALICE);
            save(alice, 12, 18, NOW);
            s.persist(alice);
            Preferences bob = new Preferences(BOB);
            save(bob, 12, 16, NOW);
            s.persist(bob);
        });

        db.inTransaction(s -> save(s.find(Preferences.class, ALICE), 12, 20, NOW.plusSeconds(60)));

        db.inTransaction(s -> {
            Preferences alice = s.find(Preferences.class, ALICE);
            assertThat(alice.getMinUnits()).isEqualByComparingTo("12");
            assertThat(alice.getMaxUnits()).isEqualByComparingTo("20");
            assertThat(alice.getUpdatedAt()).isEqualTo(NOW.plusSeconds(60));

            Preferences bob = s.find(Preferences.class, BOB);
            assertThat(bob.getMinUnits()).isEqualByComparingTo("12");
            assertThat(bob.getMaxUnits()).isEqualByComparingTo("16");
        });
    }

    @Test
    void preferencesStoreDaysOffUnavailableTimesAndCourseChoices() {
        UnavailableTime tuesdayLunch = new UnavailableTime(DayOfWeek.TUESDAY, LocalTime.of(12, 0), LocalTime.of(13, 0));
        db.inTransaction(s -> {
            Preferences p = new Preferences(ALICE);
            p.replace(null, null, List.of(DayOfWeek.FRIDAY), List.of(tuesdayLunch),
                    LocalTime.of(10, 0), LocalTime.of(17, 0),
                    List.of("CSCI 270"), List.of("CSCI 310"), NOW);
            s.persist(p);
        });

        db.inTransaction(s -> {
            Preferences p = s.find(Preferences.class, ALICE);
            assertThat(p.getMinUnits()).isNull();
            assertThat(p.getPreferredTimeStart()).isEqualTo(LocalTime.of(10, 0));
            assertThat(p.getDaysOff()).containsExactly(DayOfWeek.FRIDAY);
            assertThat(p.getUnavailableTimes()).containsExactly(tuesdayLunch);
            assertThat(p.getCourses())
                    .containsEntry("CSCI 270", CoursePreference.PREFERRED)
                    .containsEntry("CSCI 310", CoursePreference.EXCLUDED)
                    .hasSize(2);
        });
    }

    // ---- Plans ----

    @Test
    void planWithTwoSectionsIsSavedAndRetrieved() {
        Long planId = savePlan(ALICE, "Spring 2027 draft", 29930, 64001);

        // New session = new connection; nothing comes from the first session's cache.
        db.inTransaction(s -> {
            Plan plan = s.find(Plan.class, planId);
            assertThat(plan.getUserId()).isEqualTo(ALICE);
            assertThat(plan.getName()).isEqualTo("Spring 2027 draft");
            assertThat(plan.getTerm()).isEqualTo(Term.SPRING);
            assertThat(plan.getYear()).isEqualTo(2027);
            assertThat(plan.getSections()).extracting(Section::getId).containsExactlyInAnyOrder(29930, 64001);
            assertThat(plan.totalUnits()).isEqualTo(8);
            assertThat(plan.getCreatedAt()).isNotNull();
        });
    }

    @Test
    void removingOneSectionOnlyRemovesThatLink() {
        Long draft = savePlan(ALICE, "Draft", 29930, 64001);
        Long other = savePlan(ALICE, "Other", 64001);

        db.inTransaction(s -> assertThat(s.find(Plan.class, draft).removeSection(64001)).isTrue());

        db.inTransaction(s -> {
            assertThat(s.find(Plan.class, draft).getSections()).extracting(Section::getId).containsExactly(29930);
            // The section, its course, and other plans are untouched.
            assertThat(s.find(Section.class, 64001)).isNotNull();
            assertThat(s.find(Course.class, "WRIT 150")).isNotNull();
            assertThat(s.find(Plan.class, other).getSections()).extracting(Section::getId).containsExactly(64001);
        });
    }

    @Test
    void deletingPlanKeepsCatalogSections() {
        Long planId = savePlan(ALICE, "Throwaway", 29930);

        db.inTransaction(s -> s.remove(s.find(Plan.class, planId)));

        db.inTransaction(s -> {
            assertThat(s.find(Plan.class, planId)).isNull();
            assertThat(s.find(Section.class, 29930)).isNotNull();
        });
    }

    @Test
    void planTotalUnitsCountsLectureAndLabOnce() {
        Long planId = savePlan(ALICE, "103 with lab", 29901, 29905);
        db.inTransaction(s -> assertThat(s.find(Plan.class, planId).totalUnits()).isEqualTo(4));
    }

    @Test
    void plansAreOnlyFoundForTheirOwner() {
        Long planId = savePlan(ALICE, "Alice's plan", 29930);

        db.inTransaction(s -> {
            // Same query Spring Data builds for PlanRepository.findByIdAndUserId
            String jpql = "select p from Plan p where p.id = :id and p.userId = :user";
            assertThat(s.createQuery(jpql, Plan.class).setParameter("id", planId).setParameter("user", ALICE)
                    .getResultList()).hasSize(1);
            assertThat(s.createQuery(jpql, Plan.class).setParameter("id", planId).setParameter("user", BOB)
                    .getResultList()).isEmpty();
        });
    }

    // ---- Academic records and requirements (API from Person 5's branch) ----

    @Test
    void requirementWithTwoAlternativeCourses() {
        db.inTransaction(s -> {
            AcademicRecord record = new AcademicRecord(ALICE);
            record.setRequired(List.of(new Requirement(RequirementType.MAJOR,
                    "Choose one: CSCI 270 or CSCI 310", 1, List.of("CSCI 270", "CSCI 310"))));
            s.persist(record);
        });

        db.inTransaction(s -> {
            List<Requirement> requirements = s.createQuery(
                    "select r from Requirement r where r.record.userId = :user", Requirement.class)
                    .setParameter("user", ALICE).getResultList();
            assertThat(requirements).hasSize(1);
            Requirement r = requirements.get(0);
            assertThat(r.getRequirementType()).isEqualTo(RequirementType.MAJOR);
            assertThat(r.getCoursesNeeded()).isEqualTo(1);
            assertThat(r.getCourseOptions()).containsExactlyInAnyOrder("CSCI 270", "CSCI 310");
        });
    }

    @Test
    void requirementCanMatchCoursesByTag() {
        db.inTransaction(s -> {
            Tag writing = s.createQuery("select t from Tag t where t.name = 'GE-WRITING'", Tag.class).getSingleResult();
            Requirement ge = new Requirement(RequirementType.GE, "Lower-division writing", 1, List.of());
            ge.setTag(writing);
            AcademicRecord record = new AcademicRecord(ALICE);
            record.setRequired(List.of(ge));
            s.persist(record);
        });

        db.inTransaction(s -> {
            Requirement ge = s.createQuery("select r from Requirement r", Requirement.class).getSingleResult();
            assertThat(ge.getCourseOptions()).isEmpty();
            List<Course> eligible = s.createQuery(
                    "select c from Course c join c.tags t where t = :tag", Course.class)
                    .setParameter("tag", ge.getTag()).getResultList();
            assertThat(eligible).extracting(Course::getCode).containsExactly("WRIT 150");
        });
    }

    @Test
    void academicRecordKeepsEachCourseStatus() {
        Long recordId = db.fromTransaction(s -> {
            RecordCourse c103 = new RecordCourse("CSCI 103L", CourseStatus.COMPLETED);
            c103.setTaken(Term.FALL, 2025);
            // Not in the catalog: transfer credit must still be saved.
            RecordCourse math = new RecordCourse("MATH 126", CourseStatus.TRANSFERRED);
            math.setUnits(4);
            AcademicRecord record = new AcademicRecord("Computer Science (BS)", null,
                    List.of(c103, new RecordCourse("CSCI 104L", CourseStatus.INPROGRESS), math), List.of());
            record.setUserId(ALICE);
            s.persist(record);
            return record.getId();
        });

        db.inTransaction(s -> {
            AcademicRecord record = s.find(AcademicRecord.class, recordId);
            assertThat(record.getMajor()).isEqualTo("Computer Science (BS)");
            assertThat(record.getCourses()).extracting(RecordCourse::getCourseId, RecordCourse::getCourseStatus)
                    .containsExactlyInAnyOrder(
                            org.assertj.core.groups.Tuple.tuple("CSCI 103L", CourseStatus.COMPLETED),
                            org.assertj.core.groups.Tuple.tuple("CSCI 104L", CourseStatus.INPROGRESS),
                            org.assertj.core.groups.Tuple.tuple("MATH 126", CourseStatus.TRANSFERRED));
            assertThat(record.getCompletedCourseIds()).containsExactly("CSCI 103L");
            assertThat(record.getInProgressCourseIds()).containsExactly("CSCI 104L");
            assertThat(record.hasCompleted("MATH 126")).as("transfer credit counts").isTrue();
            assertThat(record.hasCompleted("CSCI 104L")).as("in progress is not completed").isFalse();
            assertThat(record.findCourse("CSCI 103L").orElseThrow().getTerm()).isEqualTo(Term.FALL);

            // The composite key was filled in from the parent record.
            assertThat(s.find(RecordCourse.class, new RecordCourseId(recordId, "CSCI 104L"))).isNotNull();
        });
    }

    @Test
    void reuploadReplacesCoursesAndRequirements() {
        Long recordId = db.fromTransaction(s -> {
            AcademicRecord record = new AcademicRecord(ALICE);
            record.setCourses(List.of(new RecordCourse("CSCI 103L", CourseStatus.INPROGRESS),
                    new RecordCourse("CSCI 170", CourseStatus.INPROGRESS)));
            record.setRequired(List.of(new Requirement(RequirementType.MAJOR, "CSCI 104L", 1, List.of("CSCI 104L"))));
            s.persist(record);
            return record.getId();
        });

        // A new STARS upload in one step: CSCI 103L is now completed (same key, so its
        // row is updated, not deleted and re-inserted), CSCI 170 is gone, CSCI 104L is new.
        db.inTransaction(s -> {
            AcademicRecord record = s.find(AcademicRecord.class, recordId);
            record.setCourses(List.of(new RecordCourse("CSCI 103L", CourseStatus.COMPLETED),
                    new RecordCourse("CSCI 104L", CourseStatus.INPROGRESS)));
            record.setRequired(List.of());
        });

        db.inTransaction(s -> {
            assertThat(count(s, "select count(*) from record_courses")).isEqualTo(2);
            assertThat(count(s, "select count(*) from requirements")).isZero();
            assertThat(count(s, "select count(*) from requirement_options")).isZero();
            AcademicRecord record = s.find(AcademicRecord.class, recordId);
            assertThat(record.getCompletedCourseIds()).containsExactly("CSCI 103L");
            assertThat(record.getInProgressCourseIds()).containsExactly("CSCI 104L");
        });
    }

    @Test
    void onlyOneAcademicRecordPerUser() {
        db.inTransaction(s -> s.persist(new AcademicRecord(ALICE)));

        assertThatThrownBy(() -> db.inTransaction(s -> s.persist(new AcademicRecord(ALICE))))
                .isInstanceOf(jakarta.persistence.PersistenceException.class);
    }

    // ---- helpers ----

    private Long savePlan(UUID user, String name, Integer... sectionIds) {
        return db.fromTransaction(s -> {
            Plan plan = new Plan(user, name, Term.SPRING, 2027);
            for (Integer id : sectionIds) plan.addSection(s.find(Section.class, id));
            s.persist(plan);
            return plan.getId();
        });
    }

    private static long count(org.hibernate.Session s, String sql) {
        return ((Number) s.createNativeQuery(sql, Long.class).getSingleResult()).longValue();
    }

    private static Course course(String code, String title, int units) {
        Course c = new Course(code);
        c.setTitle(title);
        c.setUnits(units);
        c.setDepartment(code.split(" ")[0]);
        return c;
    }

    private static Section section(int id, Term term, int year, SectionType type) {
        Section s = new Section(id);
        s.setTerm(term);
        s.setYear(year);
        s.setType(type);
        return s;
    }
}
