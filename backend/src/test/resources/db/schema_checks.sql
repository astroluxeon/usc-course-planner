-- Manual schema checks for MySQL Workbench (Testing Plan: "Database and Shared Setup").
-- The same checks run automatically in MySqlSchemaTest when TEST_MYSQL_URL is set.
--
-- How to use, on an EMPTY test database:
--   1. Run, in order, from backend/src/main/resources/db/migration/:
--        V1__create_users_table.sql, V2__create_preferences_tables.sql,
--        V3__create_catalog_academic_and_plan_tables.sql
--   2. Run backend/src/main/resources/db/dev/R__dev_seed_data.sql
--   3. Run PART A of this file. Every row should say PASS.
--   4. Run each PART B statement one at a time (Ctrl+Enter). Each one must FAIL with the error shown.
--   5. Run PART C one statement at a time.

-- =====================================================================
-- PART A: read-only checks
-- =====================================================================
SELECT check_name, expected, actual, IF(expected = actual, 'PASS', 'FAIL') AS result
FROM (
    SELECT 'tables (excluding flyway history)' AS check_name, '17' AS expected,
           CAST(COUNT(*) AS CHAR) AS actual
      FROM information_schema.tables
     WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history'
    UNION ALL
    SELECT 'foreign keys', '18', CAST(COUNT(*) AS CHAR)
      FROM information_schema.key_column_usage
     WHERE table_schema = DATABASE() AND referenced_table_name IS NOT NULL
    UNION ALL SELECT 'seed users', '2', CAST(COUNT(*) AS CHAR) FROM users
    UNION ALL SELECT 'seed courses', '7', CAST(COUNT(*) AS CHAR) FROM courses
    UNION ALL SELECT 'seed sections', '10', CAST(COUNT(*) AS CHAR) FROM sections
    UNION ALL SELECT 'seed meeting rows (one per day)', '19', CAST(COUNT(*) AS CHAR) FROM meeting_times
    UNION ALL SELECT 'seed prerequisites', '5', CAST(COUNT(*) AS CHAR) FROM course_prerequisites
    UNION ALL
    SELECT 'CSCI 270 prerequisites', 'CSCI 104L,CSCI 170',
           GROUP_CONCAT(prerequisite_code ORDER BY prerequisite_code)
      FROM course_prerequisites WHERE course_code = 'CSCI 270'
    UNION ALL
    SELECT 'alice draft plan sections', 'CSCI 201,WRIT 150',
           GROUP_CONCAT(s.course_code ORDER BY s.course_code)
      FROM plans p JOIN plan_sections ps ON ps.plan_id = p.id JOIN sections s ON s.id = ps.section_id
     WHERE p.user_id = '11111111-1111-4111-8111-111111111111' AND p.name = 'Spring 2027 draft'
    UNION ALL
    SELECT 'requirement with two alternatives', 'CSCI 270,CSCI 310',
           GROUP_CONCAT(o.course_code ORDER BY o.course_code)
      FROM requirements r JOIN requirement_options o ON o.requirement_id = r.id
     WHERE r.description LIKE 'Choose one%'
    UNION ALL
    SELECT 'alice in-progress courses', 'CSCI 104L',
           GROUP_CONCAT(rc.course_code)
      FROM record_courses rc JOIN academic_records ar ON ar.id = rc.record_id
     WHERE ar.user_id = '11111111-1111-4111-8111-111111111111' AND rc.status = 'INPROGRESS'
    UNION ALL
    SELECT 'bob units (min-max)', 'null-16.0',
           CONCAT(IFNULL(min_units, 'null'), '-', max_units)
      FROM preferences WHERE user_id = '22222222-2222-4222-8222-222222222222'
) AS checks;


-- =====================================================================
-- PART B: each statement must be REJECTED. Run them one at a time.
-- =====================================================================

-- B1. Duplicate email -> Error 1062 Duplicate entry
INSERT INTO users (id, email, password_hash)
VALUES ('33333333-3333-4333-8333-333333333333', 'alice.trojan@usc.edu', 'x');

-- B2. Duplicate primary key -> Error 1062
INSERT INTO courses (code, title, units) VALUES ('CSCI 201', 'Copy', 4);

-- B3. NULL in a NOT NULL column -> Error 1048 Column 'title' cannot be null
INSERT INTO courses (code, title, units) VALUES ('CSCI 999', NULL, 4);

-- B4. Section for a course that doesn't exist -> Error 1452 foreign key constraint fails
INSERT INTO sections (id, course_code, term, term_year, type)
VALUES (99999, 'FAKE 101', 'SPRING', 2027, 'LECTURE');

-- B5. Meeting that ends before it starts -> Error 3819 Check constraint 'ck_meeting_times_order' is violated
INSERT INTO meeting_times (section_id, day_of_week, start_time, end_time)
VALUES (29930, 'FRIDAY', '11:00', '10:00');

-- B6. min_units greater than max_units -> Error 3819 chk_preferences_units
UPDATE preferences SET min_units = 20, max_units = 12
WHERE user_id = '11111111-1111-4111-8111-111111111111';

-- B7. Unknown term -> Error 1265 Data truncated for column 'term'
INSERT INTO sections (id, course_code, term, term_year, type)
VALUES (99998, 'CSCI 201', 'WINTER', 2027, 'LECTURE');

-- B8. Deleting a course that still has sections -> Error 1451
DELETE FROM courses WHERE code = 'CSCI 201';


-- =====================================================================
-- PART C: transaction rollback (run one statement at a time; the third one fails)
-- =====================================================================
START TRANSACTION;
INSERT INTO plans (user_id, name, term, term_year)
VALUES ('22222222-2222-4222-8222-222222222222', 'rollback test', 'FALL', 2027);
-- This fails (section 99999 doesn't exist):
INSERT INTO plan_sections (plan_id, section_id) VALUES (LAST_INSERT_ID(), 99999);
ROLLBACK;
-- Expected: 0
SELECT COUNT(*) AS should_be_zero FROM plans WHERE name = 'rollback test';
