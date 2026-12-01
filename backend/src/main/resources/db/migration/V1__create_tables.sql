-- V1: initial database schema for USC Course Planner (MySQL 8.0.16+).
--
-- Flyway runs this file once on an empty database when the backend starts.
-- Hibernate runs with ddl-auto=validate, so every table and column that a
-- JPA entity maps MUST exist here with a compatible type. If you change an
-- entity, add a new migration (V2__..., V3__...). Never edit this file after
-- it has been merged and run against a shared database.
--
-- Conventions (see docs/database.md):
--   * Surrogate primary keys are called `id`.
--   * User IDs are UUID strings stored as CHAR(36).
--   * Course codes look like 'CSCI 201' / 'CSCI 103L' (VARCHAR(20)).
--   * Section IDs are USC section numbers (INT, not auto-increment).
--   * Terms are stored as term ENUM + term_year INT (e.g. SPRING, 2027).
--   * Enum columns use native MySQL ENUMs with the same values as the Java
--     enums, because Hibernate maps @Enumerated(STRING) to ENUM on MySQL.
--
-- Tables (17), in three groups:
--   User data:        users, preferences, preference_days_off,
--                     preference_unavailable_times, preference_courses,
--                     plans, plan_sections
--   Academic record:  academic_records, record_courses, requirements,
--                     requirement_options
--   Course catalog:   courses, tags, course_tags, course_prerequisites,
--                     sections, meeting_times


-- =====================================================================
-- Users (owned by auth, Person 2)
-- Columns match the User entity in the authentication PR.
-- Emails are stored trimmed and lowercased by the backend.
-- =====================================================================
CREATE TABLE users (
    id            CHAR(36)     NOT NULL,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_email UNIQUE (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;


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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX idx_courses_department ON courses (department);
-- Supports keyword search over names and descriptions (course search).
CREATE FULLTEXT INDEX ft_courses_title_description ON courses (title, description);

-- Labels such as 'CS-CORE' or 'GE-A' that link courses to requirements.
CREATE TABLE tags (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(64)  NOT NULL,
    description VARCHAR(255),
    CONSTRAINT pk_tags PRIMARY KEY (id),
    CONSTRAINT uq_tags_name UNIQUE (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE course_tags (
    course_code VARCHAR(20) NOT NULL,
    tag_id      BIGINT      NOT NULL,
    CONSTRAINT pk_course_tags PRIMARY KEY (course_code, tag_id),
    CONSTRAINT fk_course_tags_course FOREIGN KEY (course_code) REFERENCES courses (code),
    CONSTRAINT fk_course_tags_tag    FOREIGN KEY (tag_id)      REFERENCES tags (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- course_code requires prerequisite_code to be completed first.
CREATE TABLE course_prerequisites (
    course_code       VARCHAR(20) NOT NULL,
    prerequisite_code VARCHAR(20) NOT NULL,
    CONSTRAINT pk_course_prerequisites PRIMARY KEY (course_code, prerequisite_code),
    CONSTRAINT fk_course_prereq_course FOREIGN KEY (course_code)       REFERENCES courses (code),
    CONSTRAINT fk_course_prereq_prereq FOREIGN KEY (prerequisite_code) REFERENCES courses (code),
    CONSTRAINT ck_course_prereq_not_self CHECK (course_code <> prerequisite_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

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
    INDEX idx_sections_course_term (course_code, term, term_year),
    INDEX idx_sections_term (term, term_year),
    CONSTRAINT fk_sections_course FOREIGN KEY (course_code) REFERENCES courses (code),
    CONSTRAINT ck_sections_year CHECK (term_year BETWEEN 2000 AND 2100),
    CONSTRAINT ck_sections_capacity CHECK (capacity IS NULL OR capacity >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;


-- =====================================================================
-- Preferences (one row per user; Person 8)
-- NULL means the user has not set that preference.
-- Unit rules from the design: floor 8, cap 22, min <= max.
-- =====================================================================
CREATE TABLE preferences (
    user_id              CHAR(36) NOT NULL,
    min_units            INT,
    max_units            INT,
    preferred_time_start TIME,
    preferred_time_end   TIME,
    updated_at           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
                                  ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_preferences PRIMARY KEY (user_id),
    CONSTRAINT fk_preferences_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_preferences_min_units CHECK (min_units IS NULL OR min_units BETWEEN 8 AND 22),
    CONSTRAINT ck_preferences_max_units CHECK (max_units IS NULL OR max_units BETWEEN 8 AND 22),
    CONSTRAINT ck_preferences_unit_order CHECK (
        min_units IS NULL OR max_units IS NULL OR min_units <= max_units),
    CONSTRAINT ck_preferences_time_order CHECK (
        preferred_time_start IS NULL OR preferred_time_end IS NULL
        OR preferred_time_end > preferred_time_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Whole days the user wants to keep free.
CREATE TABLE preference_days_off (
    user_id     CHAR(36) NOT NULL,
    day_of_week ENUM('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY',
                     'FRIDAY', 'SATURDAY', 'SUNDAY') NOT NULL,
    CONSTRAINT pk_preference_days_off PRIMARY KEY (user_id, day_of_week),
    CONSTRAINT fk_pref_days_off_pref FOREIGN KEY (user_id)
        REFERENCES preferences (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Blocks of time on a given day when the user cannot attend class.
CREATE TABLE preference_unavailable_times (
    user_id     CHAR(36) NOT NULL,
    day_of_week ENUM('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY',
                     'FRIDAY', 'SATURDAY', 'SUNDAY') NOT NULL,
    start_time  TIME     NOT NULL,
    end_time    TIME     NOT NULL,
    CONSTRAINT pk_preference_unavailable_times PRIMARY KEY (user_id, day_of_week, start_time),
    CONSTRAINT fk_pref_unavailable_pref FOREIGN KEY (user_id)
        REFERENCES preferences (user_id) ON DELETE CASCADE,
    CONSTRAINT ck_pref_unavailable_order CHECK (end_time > start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Courses the user does (INCLUDE) or does not (EXCLUDE) want in a plan.
CREATE TABLE preference_courses (
    user_id     CHAR(36)    NOT NULL,
    course_code VARCHAR(20) NOT NULL,
    preference  ENUM('INCLUDE', 'EXCLUDE') NOT NULL,
    CONSTRAINT pk_preference_courses PRIMARY KEY (user_id, course_code),
    CONSTRAINT fk_pref_courses_pref FOREIGN KEY (user_id)
        REFERENCES preferences (user_id) ON DELETE CASCADE,
    CONSTRAINT fk_pref_courses_course FOREIGN KEY (course_code) REFERENCES courses (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;


-- =====================================================================
-- Academic record (one per user, replaced on each STARS upload; Persons 3 and 5)
-- =====================================================================
CREATE TABLE academic_records (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    user_id    CHAR(36)     NOT NULL,
    major      VARCHAR(128),
    minor      VARCHAR(128),
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
                            ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_academic_records PRIMARY KEY (id),
    CONSTRAINT uq_academic_records_user UNIQUE (user_id),
    CONSTRAINT fk_academic_records_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Alternative courses that satisfy one requirement ("CSCI 270 or CSCI 310").
-- Not a foreign key for the same reason as record_courses.course_code.
CREATE TABLE requirement_options (
    requirement_id BIGINT      NOT NULL,
    course_code    VARCHAR(20) NOT NULL,
    CONSTRAINT pk_requirement_options PRIMARY KEY (requirement_id, course_code),
    CONSTRAINT fk_requirement_options_req FOREIGN KEY (requirement_id)
        REFERENCES requirements (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;


-- =====================================================================
-- Saved plans (Persons 6 and 8)
-- A plan is one user's set of sections for one term.
-- =====================================================================
CREATE TABLE plans (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    user_id    CHAR(36)    NOT NULL,
    name       VARCHAR(64) NOT NULL,
    term       ENUM('FALL', 'SPRING', 'SUMMER') NOT NULL,
    term_year  INT         NOT NULL,
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP
                           ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_plans PRIMARY KEY (id),
    INDEX idx_plans_user_updated (user_id, updated_at),
    CONSTRAINT fk_plans_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_plans_year CHECK (term_year BETWEEN 2000 AND 2100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
