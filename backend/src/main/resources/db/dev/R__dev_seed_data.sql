-- Development seed data. NOT a schema migration.
--
-- Needs V1-V3. Loaded only with the `dev` Spring profile (application-dev.yaml), or run it
-- by hand in MySQL Workbench after the schema exists. It is a Flyway
-- *repeatable* migration (R__): Flyway re-runs it whenever this file changes,
-- so every statement is safe to run more than once.
--
-- Sample accounts (password for both: Password123!)
--   alice.trojan@usc.edu  11111111-1111-4111-8111-111111111111  CS major, full data
--   bob.trojan@usc.edu    22222222-2222-4222-8222-222222222222  only a max-units preference
--
-- Password hashes use Spring's DelegatingPasswordEncoder format: {bcrypt}$2a$10$...

-- ---------------------------------------------------------------------
-- 1. Catalog: same data as catalog/catalog.json (SPRING 2027).
--    Generated from that file. Upserts, so it agrees with CourseDataService
--    re-importing the same file on startup.
-- ---------------------------------------------------------------------
INSERT INTO tags (name, description) VALUES ('CS-CORE', 'Required lower-division CS core')
    ON DUPLICATE KEY UPDATE description = COALESCE(VALUES(description), description);
INSERT INTO tags (name, description) VALUES ('CS-UPPER', 'Upper-division CS requirement')
    ON DUPLICATE KEY UPDATE description = COALESCE(VALUES(description), description);
INSERT INTO tags (name, description) VALUES ('MATH-REQ', 'Math requirement for CS majors')
    ON DUPLICATE KEY UPDATE description = COALESCE(VALUES(description), description);
INSERT INTO tags (name, description) VALUES ('GE-WRITING', 'Writing requirement')
    ON DUPLICATE KEY UPDATE description = COALESCE(VALUES(description), description);
INSERT INTO tags (name, description) VALUES ('GE-A', 'GE Category A: The Arts')
    ON DUPLICATE KEY UPDATE description = COALESCE(VALUES(description), description);

INSERT INTO courses (code, title, units, department, description)
    VALUES ('CSCI 103L', 'Introduction to Programming', 4, 'CSCI', 'Fundamental concepts of algorithmic thinking and programming in C++.')
    ON DUPLICATE KEY UPDATE title = VALUES(title), units = VALUES(units),
        department = VALUES(department), description = VALUES(description);
INSERT INTO courses (code, title, units, department, description)
    VALUES ('CSCI 104L', 'Data Structures and Object Oriented Design', 4, 'CSCI', NULL)
    ON DUPLICATE KEY UPDATE title = VALUES(title), units = VALUES(units),
        department = VALUES(department), description = VALUES(description);
INSERT INTO courses (code, title, units, department, description)
    VALUES ('CSCI 170', 'Discrete Methods in Computer Science', 4, 'CSCI', NULL)
    ON DUPLICATE KEY UPDATE title = VALUES(title), units = VALUES(units),
        department = VALUES(department), description = VALUES(description);
INSERT INTO courses (code, title, units, department, description)
    VALUES ('CSCI 201', 'Principles of Software Development', 4, 'CSCI', NULL)
    ON DUPLICATE KEY UPDATE title = VALUES(title), units = VALUES(units),
        department = VALUES(department), description = VALUES(description);
INSERT INTO courses (code, title, units, department, description)
    VALUES ('CSCI 270', 'Introduction to Algorithms and Theory of Computing', 4, 'CSCI', NULL)
    ON DUPLICATE KEY UPDATE title = VALUES(title), units = VALUES(units),
        department = VALUES(department), description = VALUES(description);
INSERT INTO courses (code, title, units, department, description)
    VALUES ('CSCI 310', 'Software Engineering', 4, 'CSCI', NULL)
    ON DUPLICATE KEY UPDATE title = VALUES(title), units = VALUES(units),
        department = VALUES(department), description = VALUES(description);
INSERT INTO courses (code, title, units, department, description)
    VALUES ('WRIT 150', 'Writing and Critical Reasoning', 4, 'WRIT', NULL)
    ON DUPLICATE KEY UPDATE title = VALUES(title), units = VALUES(units),
        department = VALUES(department), description = VALUES(description);

INSERT INTO course_tags (course_code, tag_id)
    SELECT 'CSCI 103L', id FROM tags WHERE name = 'CS-CORE'
    ON DUPLICATE KEY UPDATE tag_id = tag_id;
INSERT INTO course_tags (course_code, tag_id)
    SELECT 'CSCI 104L', id FROM tags WHERE name = 'CS-CORE'
    ON DUPLICATE KEY UPDATE tag_id = tag_id;
INSERT INTO course_tags (course_code, tag_id)
    SELECT 'CSCI 170', id FROM tags WHERE name = 'CS-CORE'
    ON DUPLICATE KEY UPDATE tag_id = tag_id;
INSERT INTO course_tags (course_code, tag_id)
    SELECT 'CSCI 170', id FROM tags WHERE name = 'MATH-REQ'
    ON DUPLICATE KEY UPDATE tag_id = tag_id;
INSERT INTO course_tags (course_code, tag_id)
    SELECT 'CSCI 201', id FROM tags WHERE name = 'CS-CORE'
    ON DUPLICATE KEY UPDATE tag_id = tag_id;
INSERT INTO course_tags (course_code, tag_id)
    SELECT 'CSCI 270', id FROM tags WHERE name = 'CS-CORE'
    ON DUPLICATE KEY UPDATE tag_id = tag_id;
INSERT INTO course_tags (course_code, tag_id)
    SELECT 'CSCI 310', id FROM tags WHERE name = 'CS-UPPER'
    ON DUPLICATE KEY UPDATE tag_id = tag_id;
INSERT INTO course_tags (course_code, tag_id)
    SELECT 'WRIT 150', id FROM tags WHERE name = 'GE-WRITING'
    ON DUPLICATE KEY UPDATE tag_id = tag_id;
INSERT INTO course_prerequisites (course_code, prerequisite_code)
    VALUES ('CSCI 104L', 'CSCI 103L')
    ON DUPLICATE KEY UPDATE prerequisite_code = prerequisite_code;
INSERT INTO course_prerequisites (course_code, prerequisite_code)
    VALUES ('CSCI 201', 'CSCI 104L')
    ON DUPLICATE KEY UPDATE prerequisite_code = prerequisite_code;
INSERT INTO course_prerequisites (course_code, prerequisite_code)
    VALUES ('CSCI 270', 'CSCI 104L')
    ON DUPLICATE KEY UPDATE prerequisite_code = prerequisite_code;
INSERT INTO course_prerequisites (course_code, prerequisite_code)
    VALUES ('CSCI 270', 'CSCI 170')
    ON DUPLICATE KEY UPDATE prerequisite_code = prerequisite_code;
INSERT INTO course_prerequisites (course_code, prerequisite_code)
    VALUES ('CSCI 310', 'CSCI 201')
    ON DUPLICATE KEY UPDATE prerequisite_code = prerequisite_code;

INSERT INTO sections (id, course_code, term, term_year, type, instructor, capacity)
    VALUES (29901, 'CSCI 103L', 'SPRING', 2027, 'LECTURE', 'TBA', 120)
    ON DUPLICATE KEY UPDATE course_code = VALUES(course_code), term = VALUES(term),
        term_year = VALUES(term_year), type = VALUES(type),
        instructor = VALUES(instructor), capacity = VALUES(capacity);
INSERT INTO sections (id, course_code, term, term_year, type, instructor, capacity)
    VALUES (29905, 'CSCI 103L', 'SPRING', 2027, 'LAB', 'TBA', 30)
    ON DUPLICATE KEY UPDATE course_code = VALUES(course_code), term = VALUES(term),
        term_year = VALUES(term_year), type = VALUES(type),
        instructor = VALUES(instructor), capacity = VALUES(capacity);
INSERT INTO sections (id, course_code, term, term_year, type, instructor, capacity)
    VALUES (29910, 'CSCI 104L', 'SPRING', 2027, 'LECTURE', 'TBA', 150)
    ON DUPLICATE KEY UPDATE course_code = VALUES(course_code), term = VALUES(term),
        term_year = VALUES(term_year), type = VALUES(type),
        instructor = VALUES(instructor), capacity = VALUES(capacity);
INSERT INTO sections (id, course_code, term, term_year, type, instructor, capacity)
    VALUES (29911, 'CSCI 104L', 'SPRING', 2027, 'LECTURE', 'TBA', 150)
    ON DUPLICATE KEY UPDATE course_code = VALUES(course_code), term = VALUES(term),
        term_year = VALUES(term_year), type = VALUES(type),
        instructor = VALUES(instructor), capacity = VALUES(capacity);
INSERT INTO sections (id, course_code, term, term_year, type, instructor, capacity)
    VALUES (29920, 'CSCI 170', 'SPRING', 2027, 'LECTURE', 'TBA', 100)
    ON DUPLICATE KEY UPDATE course_code = VALUES(course_code), term = VALUES(term),
        term_year = VALUES(term_year), type = VALUES(type),
        instructor = VALUES(instructor), capacity = VALUES(capacity);
INSERT INTO sections (id, course_code, term, term_year, type, instructor, capacity)
    VALUES (29930, 'CSCI 201', 'SPRING', 2027, 'LECTURE', 'TBA', 120)
    ON DUPLICATE KEY UPDATE course_code = VALUES(course_code), term = VALUES(term),
        term_year = VALUES(term_year), type = VALUES(type),
        instructor = VALUES(instructor), capacity = VALUES(capacity);
INSERT INTO sections (id, course_code, term, term_year, type, instructor, capacity)
    VALUES (29940, 'CSCI 270', 'SPRING', 2027, 'LECTURE', 'TBA', 120)
    ON DUPLICATE KEY UPDATE course_code = VALUES(course_code), term = VALUES(term),
        term_year = VALUES(term_year), type = VALUES(type),
        instructor = VALUES(instructor), capacity = VALUES(capacity);
INSERT INTO sections (id, course_code, term, term_year, type, instructor, capacity)
    VALUES (29950, 'CSCI 310', 'SPRING', 2027, 'LECTURE', 'TBA', 80)
    ON DUPLICATE KEY UPDATE course_code = VALUES(course_code), term = VALUES(term),
        term_year = VALUES(term_year), type = VALUES(type),
        instructor = VALUES(instructor), capacity = VALUES(capacity);
INSERT INTO sections (id, course_code, term, term_year, type, instructor, capacity)
    VALUES (64001, 'WRIT 150', 'SPRING', 2027, 'LECTURE', 'TBA', 19)
    ON DUPLICATE KEY UPDATE course_code = VALUES(course_code), term = VALUES(term),
        term_year = VALUES(term_year), type = VALUES(type),
        instructor = VALUES(instructor), capacity = VALUES(capacity);
INSERT INTO sections (id, course_code, term, term_year, type, instructor, capacity)
    VALUES (64002, 'WRIT 150', 'SPRING', 2027, 'LECTURE', 'TBA', 19)
    ON DUPLICATE KEY UPDATE course_code = VALUES(course_code), term = VALUES(term),
        term_year = VALUES(term_year), type = VALUES(type),
        instructor = VALUES(instructor), capacity = VALUES(capacity);

-- Meeting times are replaced, the same way the catalog loader does it.
DELETE FROM meeting_times WHERE section_id IN (29901, 29905, 29910, 29911, 29920, 29930, 29940, 29950, 64001, 64002);
INSERT INTO meeting_times (section_id, day_of_week, start_time, end_time, location) VALUES
    (29901, 'MONDAY', '10:00:00', '11:50:00', 'SGM 124'),
    (29901, 'WEDNESDAY', '10:00:00', '11:50:00', 'SGM 124'),
    (29905, 'FRIDAY', '12:00:00', '13:50:00', 'SAL 126'),
    (29910, 'TUESDAY', '12:30:00', '13:50:00', 'THH 101'),
    (29910, 'THURSDAY', '12:30:00', '13:50:00', 'THH 101'),
    (29911, 'MONDAY', '14:00:00', '15:20:00', 'THH 101'),
    (29911, 'WEDNESDAY', '14:00:00', '15:20:00', 'THH 101'),
    (29920, 'TUESDAY', '09:30:00', '10:50:00', 'VKC 152'),
    (29920, 'THURSDAY', '09:30:00', '10:50:00', 'VKC 152'),
    (29930, 'TUESDAY', '14:00:00', '15:50:00', 'SGM 101'),
    (29930, 'THURSDAY', '14:00:00', '15:50:00', 'SGM 101'),
    (29940, 'MONDAY', '12:00:00', '13:50:00', 'SLH 100'),
    (29940, 'WEDNESDAY', '12:00:00', '13:50:00', 'SLH 100'),
    (29950, 'MONDAY', '16:00:00', '17:50:00', 'OHE 132'),
    (29950, 'WEDNESDAY', '16:00:00', '17:50:00', 'OHE 132'),
    (64001, 'MONDAY', '08:00:00', '09:50:00', 'THH 210'),
    (64001, 'WEDNESDAY', '08:00:00', '09:50:00', 'THH 210'),
    (64002, 'TUESDAY', '11:00:00', '12:20:00', 'THH 212'),
    (64002, 'THURSDAY', '11:00:00', '12:20:00', 'THH 212');


-- ---------------------------------------------------------------------
-- 2. Sample users. Deleting them first cascades to every row they own
--    (preferences, academic record, plans), so the inserts below start clean.
-- ---------------------------------------------------------------------
DELETE FROM users WHERE id IN ('11111111-1111-4111-8111-111111111111',
                               '22222222-2222-4222-8222-222222222222');

INSERT INTO users (id, email, password_hash) VALUES
    ('11111111-1111-4111-8111-111111111111', 'alice.trojan@usc.edu',
     '{bcrypt}$2a$10$qJBPjXKnIS0HAp7ReD1jPeLkUp/p1oby.LV2IMFk/ga0PP0Vjc3vK'),
    ('22222222-2222-4222-8222-222222222222', 'bob.trojan@usc.edu',
     '{bcrypt}$2a$10$qJBPjXKnIS0HAp7ReD1jPeLkUp/p1oby.LV2IMFk/ga0PP0Vjc3vK');


-- ---------------------------------------------------------------------
-- 3. Preferences
-- ---------------------------------------------------------------------
-- Alice: 12-18 units, classes between 10:00 and 17:00, Fridays off,
-- busy Tuesday 12:00-13:00, wants CSCI 270, doesn't want CSCI 310.
INSERT INTO preferences (user_id, min_units, max_units, preferred_time_start, preferred_time_end)
    VALUES ('11111111-1111-4111-8111-111111111111', 12, 18, '10:00:00', '17:00:00');
INSERT INTO preference_days_off (user_id, day_of_week)
    VALUES ('11111111-1111-4111-8111-111111111111', 'FRIDAY');
INSERT INTO preference_unavailable_times (user_id, day_of_week, start_time, end_time)
    VALUES ('11111111-1111-4111-8111-111111111111', 'TUESDAY', '12:00:00', '13:00:00');
INSERT INTO preference_courses (user_id, course_id, preference) VALUES
    ('11111111-1111-4111-8111-111111111111', 'CSCI 270', 'PREFERRED'),
    ('11111111-1111-4111-8111-111111111111', 'CSCI 310', 'EXCLUDED');

-- Bob: only a max (min stays NULL = "not set"; PreferencesNormalizer fills in the default).
INSERT INTO preferences (user_id, max_units)
    VALUES ('22222222-2222-4222-8222-222222222222', 16);


-- ---------------------------------------------------------------------
-- 4. Alice's academic record (what a parsed STARS report produces)
-- ---------------------------------------------------------------------
INSERT INTO academic_records (user_id, major, minor)
    VALUES ('11111111-1111-4111-8111-111111111111', 'Computer Science (BS)', NULL);
SET @alice_record = LAST_INSERT_ID();

-- MATH 126 is not in the sample catalog: record courses don't need to be.
INSERT INTO record_courses (record_id, course_code, status, title, units, term, term_year) VALUES
    (@alice_record, 'CSCI 103L', 'COMPLETED',   'Introduction to Programming', 4, 'FALL',   2025),
    (@alice_record, 'CSCI 170',  'COMPLETED',   'Discrete Methods in Computer Science', 4, 'FALL', 2025),
    (@alice_record, 'MATH 126',  'TRANSFERRED', 'Calculus II', 4, NULL, NULL),
    (@alice_record, 'CSCI 104L', 'INPROGRESS',  'Data Structures and Object Oriented Design', 4, 'SPRING', 2026);

-- One course, no alternatives.
INSERT INTO requirements (record_id, requirement_type, description, courses_needed)
    VALUES (@alice_record, 'MAJOR', 'CSCI 201: Principles of Software Development', 1);
INSERT INTO requirement_options (requirement_id, course_code) VALUES (LAST_INSERT_ID(), 'CSCI 201');

-- One requirement with two alternative courses.
INSERT INTO requirements (record_id, requirement_type, description, courses_needed)
    VALUES (@alice_record, 'MAJOR', 'Choose one: CSCI 270 or CSCI 310', 1);
SET @choose_one = LAST_INSERT_ID();
INSERT INTO requirement_options (requirement_id, course_code) VALUES
    (@choose_one, 'CSCI 270'),
    (@choose_one, 'CSCI 310');

-- Matched by tag: any course tagged GE-WRITING.
INSERT INTO requirements (record_id, requirement_type, description, courses_needed, tag_id)
    SELECT @alice_record, 'GE', 'Lower-division writing', 1, id FROM tags WHERE name = 'GE-WRITING';


-- ---------------------------------------------------------------------
-- 5. Alice's saved plans for Spring 2027
-- ---------------------------------------------------------------------
INSERT INTO plans (user_id, name, term, term_year)
    VALUES ('11111111-1111-4111-8111-111111111111', 'Spring 2027 draft', 'SPRING', 2027);
SET @draft = LAST_INSERT_ID();
-- CSCI 201 lecture + WRIT 150 = 8 units, no time conflicts.
INSERT INTO plan_sections (plan_id, section_id) VALUES (@draft, 29930), (@draft, 64001);

INSERT INTO plans (user_id, name, term, term_year)
    VALUES ('11111111-1111-4111-8111-111111111111', 'Spring 2027 with 270', 'SPRING', 2027);
SET @with270 = LAST_INSERT_ID();
INSERT INTO plan_sections (plan_id, section_id) VALUES (@with270, 29930), (@with270, 29940), (@with270, 64002);
