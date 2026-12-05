# Database

MySQL 8 (8.0.16 or newer, for CHECK constraints). The schema is created by **Flyway** from
`backend/src/main/resources/db/migration`. Hibernate runs with `ddl-auto=validate`: it checks
that the entities match the tables and fails startup if they don't, but it never changes tables.

Local class and preference times use Hibernate's `hibernate.type.java_time_use_direct_jdbc=true`.
This stores Java `LocalTime` values directly as SQL `TIME`, so a 09:00-17:00 preference
keeps those clock times even when the JVM timezone differs from the UTC JDBC setting.
The MySQL JDBC driver sets each application session to UTC for `TIMESTAMP` columns.
Plan and academic record timestamps use `Instant` and the API returns them with a `Z` suffix.
When overriding the database URL, avoid supplying conflicting timezone connection options.
This configuration does not rewrite existing rows. Check their original write configuration
before correcting any historical timestamps.

| Migration | Tables | Owner |
|---|---|---|
| `V1__create_users_table.sql` | `users` | Person 2 (auth) |
| `V2__create_preferences_tables.sql` | `preferences`, `preference_days_off`, `preference_unavailable_times`, `preference_courses` | Person 8 (preferences) |
| `V3__create_catalog_academic_and_plan_tables.sql` | the other 12 tables | Person 1 (database) |
| `V4__mark_plans_for_catalog_review.sql` | adds `plans.needs_review` for catalog changes | Catalog reconciliation |
| `V5__persist_stars_reports.java` | saves parsed STARS JSON, decimal course units, and requirement unit minima | STARS persistence |

**Every migration must run on MySQL and on H2.** The tests run the same migrations on an in-memory H2
database. So: no `ENGINE=`/`CHARSET=`, no `INDEX` inside `CREATE TABLE` (use a separate
`CREATE INDEX`), no `FULLTEXT`, no `ON UPDATE CURRENT_TIMESTAMP`. `ENUM`, `CHECK`, `AUTO_INCREMENT` and
`TIMESTAMP(6)` work on both.

V5 is a Flyway Java migration in `backend/src/main/java/db/migration`: changing a
column type requires different MySQL/H2 syntax. It selects the appropriate statement
and supplies a checksum; the other migrations remain unchanged.

| What | Where |
|---|---|
| Schema migrations | `backend/src/main/resources/db/migration/V1__...`, `V2__...`, `V3__...` |
| Dev seed data | `backend/src/main/resources/db/dev/R__dev_seed_data.sql` (only with the `dev` profile) |
| Config | `backend/src/main/resources/application.yaml`, `application-dev.yaml` |
| Entities | `backend/src/main/java/.../model/` |
| Tests | `backend/src/test/java/.../db/` |
| Manual SQL checks | `backend/src/test/resources/db/schema_checks.sql` |

## ER diagram

```mermaid
erDiagram
    users ||--o| preferences : has
    preferences ||--o{ preference_days_off : "days off"
    preferences ||--o{ preference_unavailable_times : "busy blocks"
    preferences ||--o{ preference_courses : "include/exclude"
    users ||--o| academic_records : has
    academic_records ||--o{ record_courses : "STARS courses"
    academic_records ||--o{ requirements : "remaining"
    requirements ||--o{ requirement_options : "alternatives"
    tags |o--o{ requirements : "match by tag"
    users ||--o{ plans : saves
    plans ||--o{ plan_sections : ""
    sections ||--o{ plan_sections : ""
    courses ||--o{ sections : "offered as"
    sections ||--o{ meeting_times : "meets"
    courses ||--o{ course_tags : ""
    tags ||--o{ course_tags : ""
    courses ||--o{ course_prerequisites : "requires"
    courses ||--o{ course_prerequisites : "is prereq of"

    users {
        CHAR36 id PK
        VARCHAR email UK
        VARCHAR password_hash
        TIMESTAMP created_at
    }
    preferences {
        CHAR36 user_id PK,FK
        DECIMAL min_units "NULL = not set"
        DECIMAL max_units ">= min"
        TIME preferred_time_start
        TIME preferred_time_end
        TIMESTAMP updated_at
    }
    preference_days_off {
        CHAR36 user_id PK,FK
        ENUM day_of_week PK
    }
    preference_unavailable_times {
        CHAR36 user_id PK,FK
        ENUM day_of_week PK
        TIME start_time PK
        TIME end_time
    }
    preference_courses {
        CHAR36 user_id PK,FK
        VARCHAR course_id PK "not a FK"
        ENUM preference "PREFERRED / EXCLUDED"
    }
    academic_records {
        BIGINT id PK
        CHAR36 user_id UK,FK
        VARCHAR major
        VARCHAR minor
        TIMESTAMP updated_at
        LONGTEXT stars_report
    }
    record_courses {
        BIGINT record_id PK,FK
        VARCHAR course_code PK "not a FK"
        ENUM status "COMPLETED / INPROGRESS / TRANSFERRED"
        VARCHAR title
        DECIMAL units
        ENUM term
        INT term_year
    }
    requirements {
        BIGINT id PK
        BIGINT record_id FK
        ENUM requirement_type "GE / MAJOR / MINOR / ELECTIVE"
        VARCHAR description
        INT courses_needed
        DECIMAL units_needed
        BIGINT tag_id FK "optional"
    }
    requirement_options {
        BIGINT requirement_id PK,FK
        VARCHAR course_code PK "not a FK"
    }
    plans {
        BIGINT id PK
        CHAR36 user_id FK
        VARCHAR name
        ENUM term
        INT term_year
        TIMESTAMP created_at
        TIMESTAMP updated_at
    }
    plan_sections {
        BIGINT plan_id PK,FK
        INT section_id PK,FK
    }
    courses {
        VARCHAR code PK "CSCI 201"
        VARCHAR title
        INT units
        VARCHAR department
        TEXT description
    }
    tags {
        BIGINT id PK
        VARCHAR name UK "CS-CORE, GE-A"
        VARCHAR description
    }
    course_tags {
        VARCHAR course_code PK,FK
        BIGINT tag_id PK,FK
    }
    course_prerequisites {
        VARCHAR course_code PK,FK
        VARCHAR prerequisite_code PK,FK
    }
    sections {
        INT id PK "USC section number"
        VARCHAR course_code FK
        ENUM term
        INT term_year
        ENUM type "LECTURE / DISCUSSION / LAB / QUIZ"
        VARCHAR instructor
        INT capacity
    }
    meeting_times {
        BIGINT id PK
        INT section_id FK
        ENUM day_of_week
        TIME start_time
        TIME end_time
        VARCHAR location
    }
```

GitHub renders this diagram. To export it as an image for the design document, paste the block
into <https://mermaid.live>.

## Tables and who uses them

| Group | Table | Entity | Main user |
|---|---|---|---|
| User data | `users` | `User` (from the auth PR) | Person 2 |
| | `preferences` + `preference_days_off`, `preference_unavailable_times`, `preference_courses` | `Preferences` (+ `UnavailableTime`), from Person 8's branch | Person 8 |
| | `plans`, `plan_sections` | `Plan` | Persons 6, 8 |
| Academic record | `academic_records`, `record_courses` | `AcademicRecord`, `RecordCourse` (Person 5's API + JPA mapping) | Persons 3, 5 |
| | `requirements`, `requirement_options` | `Requirement` (Person 5's API + JPA mapping) | Persons 3, 5, 6 |
| Catalog | `courses`, `tags`, `course_tags`, `course_prerequisites`, `sections`, `meeting_times` | `Course`, `Tag`, `Section`, `MeetingTime` | Persons 4, 7 |

## Design decisions

- **User-owned rows store `userId` (a `UUID`), not a `User` object.** Every service gets the ID from
  `currentUserService.requireUserId()` and queries with it (`planRepository.findByIdAndUserId(id, userId)`),
  so students can only reach their own rows. The foreign key to `users.id` still exists in MySQL, and
  deleting a user deletes everything they own (`ON DELETE CASCADE`).
- **Academic records work with and without the database.** `AcademicRecord`, `RecordCourse` and
  `Requirement` keep the API Person 5's services use (`getRequired()`, `getCourseId()`,
  `setCourses(...)`, read-only lists). To save one, call `record.setUserId(userId)` and
  `academicRecordRepository.save(record)`. On a re-upload, `setCourses` keeps the row of a course that
  is still there and updates its status, so the same `(record_id, course_code)` key is never deleted
  and re-inserted in one flush.
- **UUIDs are stored as `CHAR(36)`.** `hibernate.type.preferred_uuid_jdbc_type=CHAR` is set in
  `application.yaml`, so a plain `UUID` field maps correctly without extra annotations.
- **Terms are `term` + `term_year`** (`SPRING`, `2027`), the same as `Section`, instead of a numeric
  code. USC's code (`20271`) is `year * 10 + {SPRING: 1, SUMMER: 2, FALL: 3}` if you need it for the
  Schedule of Classes API.
- **Course codes in STARS data and preferences are not foreign keys** (`record_courses.course_code`,
  `requirement_options.course_code`, `preference_courses.course_id`). STARS reports list transfer and older courses that aren't in our
  catalog, and the parser must still be able to save them. Use `LEFT JOIN courses` or
  `courseRepository.findById(code)`.
- **Requirement categories come from tags.** The old `course_requirement_types` table is gone; a
  course's categories are its tags (`GE-A`, `CS-CORE`, ...). A requirement can list explicit course
  options, point at a tag ("any GE-A course"), or both.
- **Offered terms come from sections.** The old `course_terms` table is gone:
  `SELECT DISTINCT term FROM sections WHERE course_code = ?`. If plan generation needs "fall only"
  information for terms that aren't loaded yet, we add a column in a V2 migration.
- **Cancelled sections disappear from saved plans.** When the catalog loader deletes a section,
  `plan_sections` rows for it are deleted too, instead of making the import fail.
- **Enum columns are MySQL `ENUM`s** with exactly the Java enum names. Adding a value to a Java enum
  needs a migration that alters the column.

## Running MySQL locally

Pick one.

**Docker:**

```bash
docker run -d --name planner-mysql -p 3306:3306 \
  -e MYSQL_ROOT_PASSWORD=root \
  -e MYSQL_DATABASE=usc_course_planner \
  -e MYSQL_USER=planner -e MYSQL_PASSWORD=planner \
  mysql:8.4
```

**Installed MySQL (Workbench or `mysql` CLI), as root:**

```sql
CREATE DATABASE usc_course_planner CHARACTER SET utf8mb4;
CREATE DATABASE usc_course_planner_test CHARACTER SET utf8mb4;  -- only for MySqlSchemaTest
CREATE USER 'planner'@'%' IDENTIFIED BY 'planner';
GRANT ALL PRIVILEGES ON usc_course_planner.* TO 'planner'@'%';
GRANT ALL PRIVILEGES ON usc_course_planner_test.* TO 'planner'@'%';
```

The defaults in `application.yaml` are `localhost:3306/usc_course_planner`, user `planner`, password
`planner`. Override with `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`,
`SPRING_DATASOURCE_PASSWORD`.

Start the backend with sample data:

```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

On first start you'll see Flyway apply `V1`, `V2`, `V3` and `R__dev_seed_data`, then the catalog loader's summary.
Check with `SHOW TABLES;` (17 tables plus `flyway_schema_history`). You can log in as
`alice.trojan@usc.edu` / `Password123!`.

## Changing the schema

1. **Never edit a migration that's already on `master`.** Flyway stores a checksum and will refuse to
   start if an applied file changes.
2. Add the next number, e.g. `V6__short_description.sql`, with the `ALTER TABLE` / `CREATE TABLE`.
   Keep it H2-compatible (see the top of this file). If two branches both add `V6`, the second one
   to merge renumbers to `V7`.
3. Update the entity to match.
4. Run `./mvnw test`, and the MySQL tests below, before opening the PR.
5. Tag Person 1 on the PR, and update the ER diagram in this file.

If your local database gets into a bad state during development, drop and recreate it:
`DROP DATABASE usc_course_planner; CREATE DATABASE usc_course_planner;`, then restart the backend.

## Tests

`./mvnw test` runs:

| Test | Database | What it checks |
|---|---|---|
| `db/EntityPersistenceTest` | H2 (in memory) | Entities save and load: preferences update, plan with two sections, removing one section, requirement with two alternatives, academic record statuses, STARS re-upload |
| `db/MySqlSchemaTest` | Real MySQL, **skipped unless `TEST_MYSQL_URL` is set** | The actual migrations + seed scripts: tables, constraints, seed data, rollback, rerunning migrations |
| `db/MySqlEntityMappingTest` | Real MySQL, same switch | Hibernate `validate` against the migrated schema, plus a save/load round trip |
| `web/GlobalExceptionHandlerTest` | none | Error format and status codes |
| `model/DomainRulesTest` | none | Validation on `Plan`, `Requirement`, `AcademicRecord`, `RecordCourse` |

Run the MySQL tests against the **test** database. They wipe it (`flyway clean`) first, and refuse to
run unless the database name contains `test`:

```bash
cd backend
TEST_MYSQL_URL='jdbc:mysql://localhost:3306/usc_course_planner_test?serverTimezone=UTC' \
TEST_MYSQL_USER=planner TEST_MYSQL_PASSWORD=planner \
./mvnw test -Dtest='MySql*'
```

(Windows PowerShell: `$env:TEST_MYSQL_URL='...'; $env:TEST_MYSQL_USER='planner'; $env:TEST_MYSQL_PASSWORD='planner'; ./mvnw test "-Dtest=MySql*"`)

To check by hand instead, run `V1`, `V2`, `V3`, then `R__dev_seed_data.sql`, then
`src/test/resources/db/schema_checks.sql` in MySQL Workbench on an empty database. Each check prints
the expected and actual result.

### Testing Plan coverage (Database and Shared Setup)

| Testing Plan row | Covered by |
|---|---|
| Run the schema script on an empty database | `MySqlSchemaTest.schemaScriptCreatesExactlyTheDesignedTables`, `foreignKeysAreInPlace`; `MySqlEntityMappingTest.hibernateValidateAcceptsTheSchema`; manual Part A |
| Run the seed-data script and query the records | `MySqlSchemaTest.seedDataIsPresentWithItsRelationships`, `seedScriptCanRunAgainWithoutDuplicates`; manual Part A |
| Insert a duplicate primary key or username | `MySqlSchemaTest.duplicateEmailIsRejectedAndExistingUserIsUnchanged`, `duplicatePrimaryKeysAreRejected`, `emailUniquenessIgnoresCase`; manual B1-B2 |
| Insert NULL into a required NOT NULL field | `MySqlSchemaTest.requiredFieldsRejectNull`; manual B3 |
| Insert a section with a nonexistent course ID | `MySqlSchemaTest.sectionWithUnknownCourseIsRejected`, `otherForeignKeysRejectMissingParents`; manual B4 |
| Save minUnits 12 / maxUnits 18, then update max to 20 | `EntityPersistenceTest.preferencesUpdateMaxUnits_otherUsersUnchanged`; `MySqlSchemaTest.updatingOneUsersUnitsLeavesOtherUsersAlone`; Person 8's `PreferencesPersistenceTest` |
| Save a plan with two sections, reconnect, retrieve | `EntityPersistenceTest.planWithTwoSectionsIsSavedAndRetrieved`; `MySqlEntityMappingTest.entitiesWriteToMySql` |
| Remove one section from a saved plan | `EntityPersistenceTest.removingOneSectionOnlyRemovesThatLink`; `MySqlSchemaTest.removingASectionFromAPlanOnlyRemovesTheLink` |
| Store and retrieve one requirement with two alternatives | `EntityPersistenceTest.requirementWithTwoAlternativeCourses`; `MySqlSchemaTest.seedDataIsPresentWithItsRelationships` |
| Force a failure after the first write in a transaction | `MySqlSchemaTest.failedTransactionRollsBackEarlierWrites`; manual Part C |
| Apply a schema update, rerun previous tests | `MySqlSchemaTest.rerunningMigrationsChangesNothing`; for each future V2, rerun `./mvnw test` with `TEST_MYSQL_URL` set |
| Valid and invalid API requests follow shared conventions | `GlobalExceptionHandlerTest` (all cases) |

Extra checks beyond the plan: CHECK constraints (`checkConstraintsRejectImpossibleValues`), unknown enum
values (`enumColumnsRejectUnknownValues`), delete cascades (`deletingAUserDeletesEverythingTheyOwn`,
`deletingASectionDropsItFromPlansButKeepsPlansAndCourse`), and per-user isolation
(`EntityPersistenceTest.plansAreOnlyFoundForTheirOwner`).
