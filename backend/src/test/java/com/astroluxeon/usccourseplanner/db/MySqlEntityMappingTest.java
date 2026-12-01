package com.astroluxeon.usccourseplanner.db;

import com.astroluxeon.usccourseplanner.model.AcademicRecord;
import com.astroluxeon.usccourseplanner.model.Plan;
import com.astroluxeon.usccourseplanner.model.Preferences;
import com.astroluxeon.usccourseplanner.model.RecordCourse;
import com.astroluxeon.usccourseplanner.model.Requirement;
import com.astroluxeon.usccourseplanner.model.Section;
import com.astroluxeon.usccourseplanner.model.enums.CourseStatus;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Checks that every JPA entity matches the Flyway schema on real MySQL: the same check
 * the app does on startup with ddl-auto=validate. If this fails after you change an
 * entity, you need a new migration (docs/database.md, "Changing the schema").
 *
 * Skipped unless TEST_MYSQL_URL is set.
 */
@EnabledIfEnvironmentVariable(named = "TEST_MYSQL_URL", matches = ".+")
class MySqlEntityMappingTest {

    static final UUID ALICE = UUID.fromString(MySqlTestDatabase.ALICE);
    static final UUID BOB = UUID.fromString(MySqlTestDatabase.BOB);

    static SessionFactory db;

    @BeforeAll
    static void migrate() {
        MySqlTestDatabase.requireTestDatabase();
        MySqlTestDatabase.flyway().migrate();
        db = HibernateTestSupport.build(MySqlTestDatabase.URL, MySqlTestDatabase.USER, MySqlTestDatabase.PASSWORD, "none");
    }

    @AfterAll
    static void close() {
        if (db != null) db.close();
    }

    @Test
    void hibernateValidateAcceptsTheSchema() {
        assertThatCode(() -> HibernateTestSupport.build(
                MySqlTestDatabase.URL, MySqlTestDatabase.USER, MySqlTestDatabase.PASSWORD, "validate").close())
                .doesNotThrowAnyException();
    }

    @Test
    void entitiesReadTheSeedData() {
        inRolledBackTransaction(s -> {
            Preferences alice = s.find(Preferences.class, ALICE);
            assertThat(alice.getMinUnits()).isEqualByComparingTo("12");
            assertThat(alice.getDaysOff()).containsExactly(DayOfWeek.FRIDAY);
            assertThat(alice.getUnavailableTimes()).hasSize(1);
            assertThat(alice.getCourses()).hasSize(2);

            AcademicRecord record = s.createQuery("select r from AcademicRecord r where r.userId = :u", AcademicRecord.class)
                    .setParameter("u", ALICE).getSingleResult();
            assertThat(record.getCourses()).hasSize(4);
            assertThat(record.hasCompleted("CSCI 104L")).isFalse();
            assertThat(record.getRequired()).extracting(Requirement::getDescription)
                    .contains("Choose one: CSCI 270 or CSCI 310");

            List<Plan> plans = s.createQuery("select p from Plan p where p.userId = :u order by p.name", Plan.class)
                    .setParameter("u", ALICE).getResultList();
            assertThat(plans).extracting(Plan::getName).containsExactly("Spring 2027 draft", "Spring 2027 with 270");
            assertThat(plans.get(0).totalUnits()).isEqualTo(8);
        });
    }

    @Test
    void entitiesWriteToMySql() {
        inRolledBackTransaction(s -> {
            Plan plan = new Plan(BOB, "Bob's plan", Term.SPRING, 2027);
            plan.addSection(s.find(Section.class, 29930));
            s.persist(plan);

            Preferences bob = s.find(Preferences.class, BOB);
            bob.replace(BigDecimal.valueOf(12), BigDecimal.valueOf(20), List.of(), List.of(),
                    null, null, List.of(), List.of(), Instant.now());

            AcademicRecord record = new AcademicRecord(BOB);
            record.setCourses(List.of(new RecordCourse("CSCI 103L", CourseStatus.INPROGRESS)));
            s.persist(record);

            s.flush();
            s.clear();

            Plan saved = s.find(Plan.class, plan.getId());
            assertThat(saved.getSections()).extracting(Section::getId).containsExactly(29930);
            assertThat(s.find(Preferences.class, BOB).getMaxUnits()).isEqualByComparingTo("20");
            assertThat(s.find(AcademicRecord.class, record.getId()).getCourses()).hasSize(1);
        });
    }

    private static void inRolledBackTransaction(java.util.function.Consumer<Session> work) {
        try (Session s = db.openSession()) {
            s.beginTransaction();
            try {
                work.accept(s);
            } finally {
                s.getTransaction().rollback();
            }
        }
    }
}
