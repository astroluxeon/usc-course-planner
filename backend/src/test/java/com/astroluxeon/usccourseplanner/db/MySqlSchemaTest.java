package com.astroluxeon.usccourseplanner.db;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static com.astroluxeon.usccourseplanner.db.MySqlTestDatabase.ALICE;
import static com.astroluxeon.usccourseplanner.db.MySqlTestDatabase.BOB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Black-box tests of the real schema (V1__create_tables.sql) and seed data
 * (R__dev_seed_data.sql) on MySQL 8. Testing Plan: "Database and Shared Setup".
 *
 * Skipped unless TEST_MYSQL_URL is set (see docs/database.md). The database is wiped
 * and migrated once; every test runs in a transaction that is rolled back afterwards,
 * so tests don't affect each other.
 */
@EnabledIfEnvironmentVariable(named = "TEST_MYSQL_URL", matches = ".+")
class MySqlSchemaTest {

    // MySQL error codes
    static final int DUPLICATE_KEY = 1062;
    static final int NOT_NULL = 1048;
    static final int FK_PARENT_MISSING = 1452;
    static final int FK_CHILDREN_EXIST = 1451;
    static final int CHECK_FAILED = 3819;
    static final int BAD_ENUM_VALUE = 1265;

    static final List<String> EXPECTED_TABLES = List.of(
            "academic_records", "course_prerequisites", "course_tags", "courses", "meeting_times",
            "plan_sections", "plans", "preference_courses", "preference_days_off",
            "preference_unavailable_times", "preferences", "record_courses", "requirement_options",
            "requirements", "sections", "tags", "users");

    Connection conn;

    @BeforeAll
    static void createFreshDatabase() {
        MySqlTestDatabase.requireTestDatabase();
        Flyway flyway = MySqlTestDatabase.flyway();
        flyway.clean();
        flyway.migrate();
    }

    @BeforeEach
    void begin() throws SQLException {
        conn = MySqlTestDatabase.connect();
        conn.setAutoCommit(false);
    }

    @AfterEach
    void rollback() throws SQLException {
        conn.rollback();
        conn.close();
    }

    // ---- Schema ----

    @Test
    void schemaScriptCreatesExactlyTheDesignedTables() throws SQLException {
        List<String> tables = strings("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history'""");
        assertThat(tables).containsExactlyInAnyOrderElementsOf(EXPECTED_TABLES);
    }

    @Test
    void foreignKeysAreInPlace() throws SQLException {
        List<String> fks = strings("""
                SELECT CONCAT(table_name, '.', column_name, ' -> ', referenced_table_name, '.', referenced_column_name)
                FROM information_schema.key_column_usage
                WHERE table_schema = DATABASE() AND referenced_table_name IS NOT NULL
                ORDER BY 1""");
        assertThat(fks).contains(
                "academic_records.user_id -> users.id",
                "course_prerequisites.course_code -> courses.code",
                "course_prerequisites.prerequisite_code -> courses.code",
                "course_tags.course_code -> courses.code",
                "course_tags.tag_id -> tags.id",
                "meeting_times.section_id -> sections.id",
                "plan_sections.plan_id -> plans.id",
                "plan_sections.section_id -> sections.id",
                "plans.user_id -> users.id",
                "preference_courses.course_code -> courses.code",
                "preference_courses.user_id -> preferences.user_id",
                "preference_days_off.user_id -> preferences.user_id",
                "preference_unavailable_times.user_id -> preferences.user_id",
                "preferences.user_id -> users.id",
                "record_courses.record_id -> academic_records.id",
                "requirement_options.requirement_id -> requirements.id",
                "requirements.record_id -> academic_records.id",
                "requirements.tag_id -> tags.id",
                "sections.course_code -> courses.code");
        assertThat(fks).hasSize(19);
    }

    // ---- Seed data ----

    @Test
    void seedDataIsPresentWithItsRelationships() throws SQLException {
        assertThat(count("SELECT COUNT(*) FROM users")).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM courses")).isEqualTo(7);
        assertThat(count("SELECT COUNT(*) FROM tags")).isEqualTo(5);
        assertThat(count("SELECT COUNT(*) FROM course_tags")).isEqualTo(8);
        assertThat(count("SELECT COUNT(*) FROM course_prerequisites")).isEqualTo(5);
        assertThat(count("SELECT COUNT(*) FROM sections")).isEqualTo(10);
        assertThat(count("SELECT COUNT(*) FROM meeting_times")).isEqualTo(19);

        assertThat(strings("SELECT prerequisite_code FROM course_prerequisites WHERE course_code = 'CSCI 270' ORDER BY 1"))
                .containsExactly("CSCI 104L", "CSCI 170");

        // Alice's draft plan has two sections, CSCI 201 and WRIT 150.
        assertThat(strings("""
                SELECT s.course_code FROM plans p
                JOIN plan_sections ps ON ps.plan_id = p.id
                JOIN sections s ON s.id = ps.section_id
                WHERE p.user_id = '%s' AND p.name = 'Spring 2027 draft' ORDER BY 1""".formatted(ALICE)))
                .containsExactly("CSCI 201", "WRIT 150");

        // One requirement with two alternative courses.
        assertThat(strings("""
                SELECT o.course_code FROM requirements r
                JOIN requirement_options o ON o.requirement_id = r.id
                WHERE r.description LIKE 'Choose one%' ORDER BY 1"""))
                .containsExactly("CSCI 270", "CSCI 310");

        assertThat(strings("""
                SELECT CONCAT(rc.course_code, '=', rc.status) FROM record_courses rc
                JOIN academic_records ar ON ar.id = rc.record_id
                WHERE ar.user_id = '%s' ORDER BY 1""".formatted(ALICE)))
                .containsExactly("CSCI 103L=COMPLETED", "CSCI 104L=INPROGRESS", "CSCI 170=COMPLETED", "MATH 126=TRANSFERRED");

        assertThat(strings("SELECT CONCAT(IFNULL(min_units, 'null'), '-', max_units) FROM preferences WHERE user_id = '%s'".formatted(BOB)))
                .containsExactly("null-16");
    }

    @Test
    void seedScriptCanRunAgainWithoutDuplicates() throws SQLException {
        long users = count("SELECT COUNT(*) FROM users");
        long plans = count("SELECT COUNT(*) FROM plans");
        long meetings = count("SELECT COUNT(*) FROM meeting_times");
        long courseTags = count("SELECT COUNT(*) FROM course_tags");

        ScriptUtils.executeSqlScript(conn, new ClassPathResource("db/dev/R__dev_seed_data.sql"));

        assertThat(count("SELECT COUNT(*) FROM users")).isEqualTo(users);
        assertThat(count("SELECT COUNT(*) FROM plans")).isEqualTo(plans);
        assertThat(count("SELECT COUNT(*) FROM meeting_times")).isEqualTo(meetings);
        assertThat(count("SELECT COUNT(*) FROM course_tags")).isEqualTo(courseTags);
    }

    // ---- Constraints ----

    @Test
    void duplicateEmailIsRejectedAndExistingUserIsUnchanged() throws SQLException {
        String before = strings("SELECT password_hash FROM users WHERE email = 'alice.trojan@usc.edu'").get(0);

        assertRejected(DUPLICATE_KEY, """
                INSERT INTO users (id, email, password_hash)
                VALUES ('33333333-3333-4333-8333-333333333333', 'alice.trojan@usc.edu', 'x')""");

        assertThat(count("SELECT COUNT(*) FROM users")).isEqualTo(2);
        assertThat(strings("SELECT password_hash FROM users WHERE email = 'alice.trojan@usc.edu'")).containsExactly(before);
    }

    @Test
    void emailUniquenessIgnoresCase() {
        assertRejected(DUPLICATE_KEY, """
                INSERT INTO users (id, email, password_hash)
                VALUES ('33333333-3333-4333-8333-333333333333', 'ALICE.TROJAN@usc.edu', 'x')""");
    }

    @Test
    void duplicatePrimaryKeysAreRejected() throws SQLException {
        assertRejected(DUPLICATE_KEY, """
                INSERT INTO users (id, email, password_hash)
                VALUES ('%s', 'someone.else@usc.edu', 'x')""".formatted(ALICE));
        assertRejected(DUPLICATE_KEY, "INSERT INTO courses (code, title, units) VALUES ('CSCI 201', 'Copy', 4)");
        assertRejected(DUPLICATE_KEY, """
                INSERT INTO sections (id, course_code, term, term_year, type)
                VALUES (29930, 'CSCI 310', 'SPRING', 2027, 'LECTURE')""");
        assertThat(strings("SELECT title FROM courses WHERE code = 'CSCI 201'"))
                .containsExactly("Principles of Software Development");
    }

    @Test
    void requiredFieldsRejectNull() {
        assertRejected(NOT_NULL, "INSERT INTO courses (code, title, units) VALUES ('CSCI 999', NULL, 4)");
        assertRejected(NOT_NULL, "INSERT INTO users (id, email, password_hash) VALUES ('33333333-3333-4333-8333-333333333333', 'c@usc.edu', NULL)");
        assertRejected(NOT_NULL, "INSERT INTO meeting_times (section_id, day_of_week, start_time, end_time) VALUES (29930, 'MONDAY', NULL, '10:00')");
        assertRejected(NOT_NULL, "INSERT INTO plans (user_id, name, term, term_year) VALUES ('%s', NULL, 'SPRING', 2027)".formatted(ALICE));
    }

    @Test
    void sectionWithUnknownCourseIsRejected() throws SQLException {
        assertRejected(FK_PARENT_MISSING, """
                INSERT INTO sections (id, course_code, term, term_year, type)
                VALUES (99999, 'FAKE 101', 'SPRING', 2027, 'LECTURE')""");
        assertThat(count("SELECT COUNT(*) FROM sections WHERE id = 99999")).isZero();
    }

    @Test
    void otherForeignKeysRejectMissingParents() {
        assertRejected(FK_PARENT_MISSING, "INSERT INTO meeting_times (section_id, day_of_week, start_time, end_time) VALUES (99999, 'MONDAY', '10:00', '11:00')");
        assertRejected(FK_PARENT_MISSING, "INSERT INTO plans (user_id, name, term, term_year) VALUES ('99999999-9999-4999-8999-999999999999', 'x', 'SPRING', 2027)");
        assertRejected(FK_PARENT_MISSING, "INSERT INTO plan_sections (plan_id, section_id) SELECT id, 99999 FROM plans LIMIT 1");
        assertRejected(FK_PARENT_MISSING, "INSERT INTO course_prerequisites (course_code, prerequisite_code) VALUES ('CSCI 201', 'FAKE 101')");
        assertRejected(FK_PARENT_MISSING, "INSERT INTO preference_courses (user_id, course_code, preference) VALUES ('%s', 'FAKE 101', 'EXCLUDE')".formatted(ALICE));
    }

    @Test
    void studentCoursesDontNeedToBeInTheCatalog() throws SQLException {
        // Transfer/older courses from STARS must save even if the catalog doesn't have them.
        exec("""
                INSERT INTO record_courses (record_id, course_code, status)
                SELECT id, 'PHYS 151', 'TRANSFERRED' FROM academic_records WHERE user_id = '%s'""".formatted(ALICE));
        assertThat(count("SELECT COUNT(*) FROM record_courses WHERE course_code = 'PHYS 151'")).isEqualTo(1);
    }

    @Test
    void checkConstraintsRejectImpossibleValues() {
        assertRejected(CHECK_FAILED, "INSERT INTO meeting_times (section_id, day_of_week, start_time, end_time) VALUES (29930, 'FRIDAY', '11:00', '10:00')");
        assertRejected(CHECK_FAILED, "INSERT INTO courses (code, title, units) VALUES ('CSCI 998', 'Too big', 9)");
        assertRejected(CHECK_FAILED, "INSERT INTO course_prerequisites (course_code, prerequisite_code) VALUES ('CSCI 201', 'CSCI 201')");
        assertRejected(CHECK_FAILED, "UPDATE preferences SET min_units = 20, max_units = 12 WHERE user_id = '%s'".formatted(ALICE));
        assertRejected(CHECK_FAILED, "UPDATE preferences SET max_units = 23 WHERE user_id = '%s'".formatted(ALICE));
        assertRejected(CHECK_FAILED, "UPDATE preferences SET min_units = 7 WHERE user_id = '%s'".formatted(ALICE));
        assertRejected(CHECK_FAILED, "UPDATE preferences SET preferred_time_end = '09:00' WHERE user_id = '%s'".formatted(ALICE));
        assertRejected(CHECK_FAILED, "UPDATE requirements SET courses_needed = 0 LIMIT 1");
    }

    @Test
    void enumColumnsRejectUnknownValues() {
        // Requires strict SQL mode (the MySQL 8 default).
        assertRejected(BAD_ENUM_VALUE, "INSERT INTO sections (id, course_code, term, term_year, type) VALUES (99998, 'CSCI 201', 'WINTER', 2027, 'LECTURE')");
        assertRejected(BAD_ENUM_VALUE, "UPDATE record_courses SET status = 'DROPPED' LIMIT 1");
    }

    // ---- Updates and deletes (component rows of the Testing Plan, done in SQL) ----

    @Test
    void updatingOneUsersUnitsLeavesOtherUsersAlone() throws SQLException {
        exec("UPDATE preferences SET max_units = 20 WHERE user_id = '%s'".formatted(ALICE));

        assertThat(strings("SELECT CONCAT(min_units, '-', max_units) FROM preferences WHERE user_id = '%s'".formatted(ALICE)))
                .containsExactly("12-20");
        assertThat(strings("SELECT CONCAT(IFNULL(min_units, 'null'), '-', max_units) FROM preferences WHERE user_id = '%s'".formatted(BOB)))
                .containsExactly("null-16");
    }

    @Test
    void removingASectionFromAPlanOnlyRemovesTheLink() throws SQLException {
        long sectionsBefore = count("SELECT COUNT(*) FROM sections");
        long otherPlanLinks = count("SELECT COUNT(*) FROM plan_sections ps JOIN plans p ON p.id = ps.plan_id WHERE p.name = 'Spring 2027 with 270'");

        exec("""
                DELETE ps FROM plan_sections ps JOIN plans p ON p.id = ps.plan_id
                WHERE p.name = 'Spring 2027 draft' AND ps.section_id = 64001""");

        assertThat(strings("""
                SELECT ps.section_id FROM plan_sections ps JOIN plans p ON p.id = ps.plan_id
                WHERE p.name = 'Spring 2027 draft'"""))
                .containsExactly("29930");
        assertThat(count("SELECT COUNT(*) FROM sections")).isEqualTo(sectionsBefore);
        assertThat(count("SELECT COUNT(*) FROM plan_sections ps JOIN plans p ON p.id = ps.plan_id WHERE p.name = 'Spring 2027 with 270'"))
                .isEqualTo(otherPlanLinks);
    }

    @Test
    void deletingAUserDeletesEverythingTheyOwn() throws SQLException {
        exec("DELETE FROM users WHERE id = '%s'".formatted(ALICE));

        assertThat(count("SELECT COUNT(*) FROM preferences WHERE user_id = '%s'".formatted(ALICE))).isZero();
        assertThat(count("SELECT COUNT(*) FROM preference_days_off WHERE user_id = '%s'".formatted(ALICE))).isZero();
        assertThat(count("SELECT COUNT(*) FROM preference_courses WHERE user_id = '%s'".formatted(ALICE))).isZero();
        assertThat(count("SELECT COUNT(*) FROM academic_records WHERE user_id = '%s'".formatted(ALICE))).isZero();
        assertThat(count("SELECT COUNT(*) FROM record_courses")).isZero();
        assertThat(count("SELECT COUNT(*) FROM requirements")).isZero();
        assertThat(count("SELECT COUNT(*) FROM requirement_options")).isZero();
        assertThat(count("SELECT COUNT(*) FROM plans")).isZero();
        assertThat(count("SELECT COUNT(*) FROM plan_sections")).isZero();
        // Bob and the catalog are untouched.
        assertThat(count("SELECT COUNT(*) FROM preferences WHERE user_id = '%s'".formatted(BOB))).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM sections")).isEqualTo(10);
    }

    @Test
    void deletingASectionDropsItFromPlansButKeepsPlansAndCourse() throws SQLException {
        long plans = count("SELECT COUNT(*) FROM plans");

        exec("DELETE FROM sections WHERE id = 64001");

        assertThat(count("SELECT COUNT(*) FROM plan_sections WHERE section_id = 64001")).isZero();
        assertThat(count("SELECT COUNT(*) FROM meeting_times WHERE section_id = 64001")).isZero();
        assertThat(count("SELECT COUNT(*) FROM plans")).isEqualTo(plans);
        assertThat(count("SELECT COUNT(*) FROM courses WHERE code = 'WRIT 150'")).isEqualTo(1);
    }

    @Test
    void courseWithSectionsCannotBeDeleted() {
        assertRejected(FK_CHILDREN_EXIST, "DELETE FROM courses WHERE code = 'CSCI 201'");
    }

    // ---- Transactions and regression ----

    @Test
    void failedTransactionRollsBackEarlierWrites() throws SQLException {
        try (Connection tx = MySqlTestDatabase.connect(); Connection observer = MySqlTestDatabase.connect()) {
            tx.setAutoCommit(false);
            try (Statement st = tx.createStatement()) {
                st.executeUpdate("INSERT INTO plans (user_id, name, term, term_year) VALUES ('%s', 'rollback test', 'FALL', 2027)".formatted(BOB));
                assertThatThrownBy(() -> st.executeUpdate(
                        "INSERT INTO plan_sections (plan_id, section_id) VALUES (LAST_INSERT_ID(), 99999)"))
                        .isInstanceOf(SQLException.class);
            }
            tx.rollback();

            try (Statement st = observer.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM plans WHERE name = 'rollback test'")) {
                rs.next();
                assertThat(rs.getLong(1)).isZero();
            }
        }
    }

    @Test
    void rerunningMigrationsChangesNothing() throws SQLException {
        long users = count("SELECT COUNT(*) FROM users");

        MigrateResult result = MySqlTestDatabase.flyway().migrate();

        assertThat(result.migrationsExecuted).isZero();
        assertThat(MySqlTestDatabase.flyway().validateWithResult().validationSuccessful).isTrue();
        assertThat(count("SELECT COUNT(*) FROM users")).isEqualTo(users);
    }

    // ---- helpers ----

    private void exec(String sql) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute(sql);
        }
    }

    private long count(String sql) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private List<String> strings(String sql) throws SQLException {
        List<String> out = new ArrayList<>();
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) out.add(rs.getString(1));
        }
        return out;
    }

    private void assertRejected(int expectedErrorCode, String sql) {
        assertThatThrownBy(() -> exec(sql))
                .as(sql)
                .isInstanceOf(SQLException.class)
                .satisfies(e -> assertThat(((SQLException) e).getErrorCode()).as("MySQL error code").isEqualTo(expectedErrorCode));
    }
}
