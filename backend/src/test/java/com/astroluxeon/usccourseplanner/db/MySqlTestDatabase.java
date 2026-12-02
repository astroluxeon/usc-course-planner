package com.astroluxeon.usccourseplanner.db;

import org.flywaydb.core.Flyway;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Connection settings for the opt-in MySQL tests.
 *
 *   TEST_MYSQL_URL=jdbc:mysql://localhost:3306/usc_course_planner_test?serverTimezone=UTC
 *   TEST_MYSQL_USER=planner          (default: planner)
 *   TEST_MYSQL_PASSWORD=planner      (default: planner)
 *
 * The tests wipe this database, so the name must contain "test".
 */
final class MySqlTestDatabase {

    static final String URL = System.getenv("TEST_MYSQL_URL");
    static final String USER = envOr("TEST_MYSQL_USER", "planner");
    static final String PASSWORD = envOr("TEST_MYSQL_PASSWORD", "planner");

    static final String ALICE = "11111111-1111-4111-8111-111111111111";
    static final String BOB = "22222222-2222-4222-8222-222222222222";

    private MySqlTestDatabase() {}

    static void requireTestDatabase() {
        String path = URL.contains("?") ? URL.substring(0, URL.indexOf('?')) : URL;
        String database = path.substring(path.lastIndexOf('/') + 1);
        if (!database.toLowerCase().contains("test")) {
            throw new IllegalStateException("Refusing to wipe database \"" + database
                    + "\": TEST_MYSQL_URL must point at a database whose name contains \"test\"");
        }
    }

    /** Schema migrations plus the dev seed data, exactly as the `dev` profile runs them. */
    static Flyway flyway() {
        return Flyway.configure()
                .dataSource(URL, USER, PASSWORD)
                .locations("classpath:db/migration", "classpath:db/dev")
                .cleanDisabled(false)
                .load();
    }

    static Connection connect() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    private static String envOr(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
