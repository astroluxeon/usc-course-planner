-- Scheduling preferences, one row per student (Preferences API).
-- preference_days_off follows the detailed design. preference_unavailable_times and
-- preference_courses are additions for "unavailable times" and "courses I do / don't want",
-- which the requirements and GUI mockup include but the original schema left out.
-- course_id has no foreign key yet because no migration creates the courses table.

CREATE TABLE preferences (
    user_id              CHAR(36)     NOT NULL,
    min_units            DECIMAL(3,1) NULL,
    max_units            DECIMAL(3,1) NULL,
    preferred_time_start TIME         NULL,
    preferred_time_end   TIME         NULL,
    updated_at           TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (user_id),
    CONSTRAINT fk_preferences_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_preferences_units CHECK (min_units IS NULL OR max_units IS NULL OR min_units <= max_units),
    CONSTRAINT chk_preferences_time CHECK (preferred_time_start IS NULL OR preferred_time_end IS NULL
                                           OR preferred_time_start < preferred_time_end)
);

CREATE TABLE preference_days_off (
    user_id     CHAR(36) NOT NULL,
    day_of_week ENUM('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY') NOT NULL,
    PRIMARY KEY (user_id, day_of_week),
    CONSTRAINT fk_days_off_preferences FOREIGN KEY (user_id) REFERENCES preferences (user_id) ON DELETE CASCADE
);

-- Overlapping ranges are merged before saving, so (user, day, start) is unique.
CREATE TABLE preference_unavailable_times (
    user_id     CHAR(36) NOT NULL,
    day_of_week ENUM('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY') NOT NULL,
    start_time  TIME     NOT NULL,
    end_time    TIME     NOT NULL,
    PRIMARY KEY (user_id, day_of_week, start_time),
    CONSTRAINT fk_unavailable_preferences FOREIGN KEY (user_id) REFERENCES preferences (user_id) ON DELETE CASCADE,
    CONSTRAINT chk_unavailable_range CHECK (start_time < end_time)
);

-- One row per course; the primary key stops a course being both preferred and excluded.
CREATE TABLE preference_courses (
    user_id    CHAR(36)    NOT NULL,
    course_id  VARCHAR(16) NOT NULL,
    preference ENUM('PREFERRED', 'EXCLUDED') NOT NULL,
    PRIMARY KEY (user_id, course_id),
    CONSTRAINT fk_courses_preferences FOREIGN KEY (user_id) REFERENCES preferences (user_id) ON DELETE CASCADE
);
