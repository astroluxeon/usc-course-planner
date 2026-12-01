-- V3: course catalog, academic records, and saved plans (Person 1, database).
--
-- V1 (users, Person 2) and V2 (preferences, Person 8) come first; this file adds
-- the remaining 12 tables. Together they are the full schema (17 tables).
--
-- Flyway runs these files once, in order. Never edit a migration after it has been
-- merged; add V4__... instead. Hibernate runs with ddl-auto=validate, so every column
-- an entity maps must exist here with a compatible type.
--
-- This file must run on MySQL 8 AND on the in-memory H2 database the tests use, so it
-- avoids MySQL-only syntax: no ENGINE/CHARSET clauses, no inline INDEX, no FULLTEXT,
-- no ON UPDATE. MySQL 8 already defaults to InnoDB and utf8mb4.
--
-- Conventions (docs/database.md):
--   * Course codes look like 'CSCI 201' / 'CSCI 103L' (VARCHAR(20)).
--   * Section IDs are USC section numbers (INT, not auto-increment).
--   * Terms are term ENUM + term_year INT (e.g. SPRING, 2027).
--   * ENUM values are exactly the Java enum names.


-- =====================================================================
-- Course catalog (loaded by CourseDataService, Person 4)
-- Columns match model/Course, Tag, Section, MeetingTime.
-- =====================================================================
CREATE TABLE courses (
    code        VARCHAR(20)  NOT NULL,
    title       VARCHAR(200) NOT NULL,
    units       INT          NOT NULL,
    department  VARCHAR(10),
    description TEXT,
    CONSTRAINT pk_courses PRIMARY KEY (code),
    CONSTRAINT ck_courses_units CHECK (units BETWEEN 1 AND 8)
);

CREATE INDEX idx_courses_department ON courses (department);

-- Labels such as 'CS-CORE' or 'GE-A' that link courses to requirements.
CREATE TABLE tags (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(64)  NOT NULL,
    description VARCHAR(255),
    CONSTRAINT pk_tags PRIMARY KEY (id),
    CONSTRAINT uq_tags_name UNIQUE (name)
);

CREATE TABLE course_tags (
    course_code VARCHAR(20) NOT NULL,
    tag_id      BIGINT      NOT NULL,
    CONSTRAINT pk_course_tags PRIMARY KEY (course_code, tag_id),
    CONSTRAINT fk_course_tags_course FOREIGN KEY (course_code) REFERENCES courses (code),
    CONSTRAINT fk_course_tags_tag    FOREIGN KEY (tag_id)      REFERENCES tags (id)
);

-- course_code requires prerequisite_code to be completed first.
CREATE TABLE course_prerequisites (
    course_code       VARCHAR(20) NOT NULL,
    prerequisite_code VARCHAR(20) NOT NULL,
    CONSTRAINT pk_course_prerequisites PRIMARY KEY (course_code, prerequisite_code),
    CONSTRAINT fk_course_prereq_course FOREIGN KEY (course_code)       REFERENCES courses (code),
    CONSTRAINT fk_course_prereq_prereq FOREIGN KEY (prerequisite_code) REFERENCES courses (code),
    CONSTRAINT ck_course_prereq_not_self CHECK (course_code <> prerequisite_code)
);

-- One offering of a course in one term. id is the USC section number.
CREATE TABLE sections (
    id          INT          NOT NULL,
    course_code VARCHAR(20)  NOT NULL,
    term        ENUM('FALL', 'SPRING', 'SUMMER') NOT NULL,
    term_year   INT          NOT NULL,
    type        ENUM('LECTURE', 'DISCUSSION', 'LAB', 'QUIZ') NOT NULL,
    instructor  VARCHAR(120),
    capacity    INT,
    CONSTRAINT pk_sections PRIMARY KEY (id),
    CONSTRAINT fk_sections_course FOREIGN KEY (course_code) REFERENCES courses (code),
    CONSTRAINT ck_sections_year CHECK (term_year BETWEEN 2000 AND 2100),
    CONSTRAINT ck_sections_capacity CHECK (capacity IS NULL OR capacity >= 0)
);

CREATE INDEX idx_sections_course_term ON sections (course_code, term, term_year);
CREATE INDEX idx_sections_term ON sections (term, term_year);

-- One row per meeting day. A Mon/Wed lecture is two rows.
-- A section with TBA times has no rows here.
CREATE TABLE meeting_times (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    section_id  INT         NOT NULL,
    day_of_week ENUM('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY',
                     'FRIDAY', 'SATURDAY', 'SUNDAY') NOT NULL,
    start_time  TIME        NOT NULL,
    end_time    TIME        NOT NULL,
    location    VARCHAR(60),
    CONSTRAINT pk_meeting_times PRIMARY KEY (id),
    CONSTRAINT fk_meeting_times_section FOREIGN KEY (section_id)
        REFERENCES sections (id) ON DELETE CASCADE,
    CONSTRAINT ck_meeting_times_order CHECK (end_time > start_time)
);


-- =====================================================================
-- Academic record (one per user, replaced on each STARS upload; Persons 3 and 5)
-- =====================================================================
CREATE TABLE academic_records (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    user_id    CHAR(36)     NOT NULL,
    major      VARCHAR(128),
    minor      VARCHAR(128),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_academic_records PRIMARY KEY (id),
    CONSTRAINT uq_academic_records_user UNIQUE (user_id),
    CONSTRAINT fk_academic_records_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE
);

-- Courses on a student's STARS report. Status belongs to the student, not the catalog.
-- course_code is intentionally NOT a foreign key: STARS lists transfer and older
-- courses that may not be in the loaded catalog. Join with LEFT JOIN courses.
CREATE TABLE record_courses (
    record_id   BIGINT       NOT NULL,
    course_code VARCHAR(20)  NOT NULL,
    status      ENUM('COMPLETED', 'INPROGRESS', 'TRANSFERRED') NOT NULL,
    title       VARCHAR(200),
    units       INT,
    term        ENUM('FALL', 'SPRING', 'SUMMER'),
    term_year   INT,
    CONSTRAINT pk_record_courses PRIMARY KEY (record_id, course_code),
    CONSTRAINT fk_record_courses_record FOREIGN KEY (record_id)
        REFERENCES academic_records (id) ON DELETE CASCADE,
    CONSTRAINT ck_record_courses_units CHECK (units IS NULL OR units >= 0)
);

-- Remaining (unmet) degree requirements parsed from STARS.
-- Eligible courses come from requirement_options and/or every course with tag_id.
CREATE TABLE requirements (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    record_id        BIGINT       NOT NULL,
    requirement_type ENUM('GE', 'MAJOR', 'MINOR', 'ELECTIVE') NOT NULL,
    description      VARCHAR(255) NOT NULL,
    courses_needed   INT          NOT NULL DEFAULT 1,
    tag_id           BIGINT,
    CONSTRAINT pk_requirements PRIMARY KEY (id),
    CONSTRAINT fk_requirements_record FOREIGN KEY (record_id)
        REFERENCES academic_records (id) ON DELETE CASCADE,
    CONSTRAINT fk_requirements_tag FOREIGN KEY (tag_id)
        REFERENCES tags (id) ON DELETE SET NULL,
    CONSTRAINT ck_requirements_courses_needed CHECK (courses_needed >= 1)
);

-- Alternative courses that satisfy one requirement ("CSCI 270 or CSCI 310").
-- Not a foreign key for the same reason as record_courses.course_code.
CREATE TABLE requirement_options (
    requirement_id BIGINT      NOT NULL,
    course_code    VARCHAR(20) NOT NULL,
    CONSTRAINT pk_requirement_options PRIMARY KEY (requirement_id, course_code),
    CONSTRAINT fk_requirement_options_req FOREIGN KEY (requirement_id)
        REFERENCES requirements (id) ON DELETE CASCADE
);


-- =====================================================================
-- Saved plans (Persons 6 and 8)
-- A plan is one user's set of sections for one term.
-- =====================================================================
CREATE TABLE plans (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    user_id    CHAR(36)     NOT NULL,
    name       VARCHAR(64)  NOT NULL,
    term       ENUM('FALL', 'SPRING', 'SUMMER') NOT NULL,
    term_year  INT          NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_plans PRIMARY KEY (id),
    CONSTRAINT fk_plans_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_plans_year CHECK (term_year BETWEEN 2000 AND 2100)
);

CREATE INDEX idx_plans_user_updated ON plans (user_id, updated_at);

-- If the catalog loader deletes a cancelled section, it disappears from
-- saved plans too (ON DELETE CASCADE) instead of blocking the import.
CREATE TABLE plan_sections (
    plan_id    BIGINT NOT NULL,
    section_id INT    NOT NULL,
    CONSTRAINT pk_plan_sections PRIMARY KEY (plan_id, section_id),
    CONSTRAINT fk_plan_sections_plan FOREIGN KEY (plan_id)
        REFERENCES plans (id) ON DELETE CASCADE,
    CONSTRAINT fk_plan_sections_section FOREIGN KEY (section_id)
        REFERENCES sections (id) ON DELETE CASCADE
);
