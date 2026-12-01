# Academic progress and prerequisites

This feature consumes an `AcademicRecord` after STARS parsing and works with the
catalog models and JSON loader from PR #4. STARS parsing, controllers, and plan
generation remain separate work. `AcademicRecord`, `RecordCourse`, and
`Requirement` are JPA entities from PR #5, with their domain constructors,
validation, and read-only collection access preserved. Set the record's owner
with `setUserId(userId)` before saving through `AcademicRecordRepository`.
The catalog `Course`, `Section`, `MeetingTime`, and `Tag` classes are also JPA entities.
See [database setup](../docs/database.md) for migrations and connection settings.

## Parser contract

- Populate `major`, optional `minor`, `courses`, and `required` using the
  `AcademicRecord` constructor or setters.
- Each `RecordCourse` contains a canonical catalog course ID and one of
  `COMPLETED`, `INPROGRESS`, or `TRANSFERRED`. Resolve repeated attempts to one
  effective status per ID before constructing the record; duplicate IDs are
  rejected. A transfer must use the credited USC equivalent course ID.
- Course IDs are compared exactly, including suffixes. The parser and catalog
  loader must agree on canonical IDs; this layer does not infer equivalences.
- Each `Requirement` represents an **unmet** STARS requirement, following the
  design's `requirements` / `requirement_options` schema. It holds a type,
  description, positive `coursesNeeded`, and alternative `courseOptions` IDs.
  The required count is the number **still needed as reported by STARS**. Do not
  subtract recorded courses from that count again. Omit fulfilled requirements.
- Keep distinct requirements separate. One requirement with options `[A, B]`
  and count 1 means A **or** B. Two requirements containing `[A]` and `[B]` mean
  A **and** B. A count of 2 requires two distinct options; duplicate option IDs
  are removed. Empty or incomplete option lists preserve unresolved requirements
  without inventing eligible courses. Such requirements need catalog resolution
  before a planner can fulfill them.
- All collections are copied and exposed read-only. To change progress, replace
  the course/requirement collections; filtering never mutates the parsed report.
  On re-upload, an existing course keeps its database row and receives the new
  status and metadata. Removed courses and requirements are deleted through
  orphan removal. Access lazy relationships inside a transaction.

## Catalog and planner contract

`PrerequisiteService` accepts a course ID and its prerequisite IDs. The catalog
uses `Course.code` as its ID, `title` as its name, integer `units`, and a
`Set<Course>` relationship for `prerequisites`. These replace the earlier
scaffold's `courseID`, `courseName`, and `prerequisiteCourseIDs`; keeping duplicate
fields would let the loader and eligibility checks disagree. Catalog codes use
one space, for example `CSCI 104L`, and parser output must use the same format.

Construct the prerequisite map while the catalog relationships are loaded
(inside a transaction when using repositories):

```java
Map<String, List<String>> prerequisites = catalogCourses.stream().collect(
        Collectors.toMap(Course::getCode,
                course -> course.getPrerequisites().stream().map(Course::getCode).toList()));
```

`Course` uses Lombok getters/setters and a public no-argument constructor, plus
the catalog's `Course(String code)`, `addSection`, and `removeSection` helpers.
Use the section helpers when changing ownership so the owning side is populated
and orphan removal works. All catalog collections have mutable defaults.
`courseStatus`, `requirementTypes`, and `offeredTerms` remain available as
transient planning metadata and are not persisted or populated by the catalog
loader. Per-student progress belongs in `RecordCourse`, requirement tags in
`Course.tags`, and actual term offerings in `Section`.

```java
AcademicRecord record = new AcademicRecord("Computer Science", null,
        List.of(new RecordCourse("CSCI 104L", CourseStatus.COMPLETED),
                new RecordCourse("CSCI 170", CourseStatus.TRANSFERRED),
                new RecordCourse("CSCI 201", CourseStatus.INPROGRESS)),
        List.of(new Requirement(RequirementType.MAJOR, "Core", 1,
                List.of("CSCI 270", "CSCI 310"))));

Map<String, List<String>> prerequisites = Map.of(
        "CSCI 270", List.of("CSCI 104L", "CSCI 170"),
        "CSCI 310", List.of("CSCI 201"));

PrerequisiteService prerequisiteService = new PrerequisiteService();
AcademicProgressService progressService = new AcademicProgressService(prerequisiteService);

// {CSCI 270, CSCI 310}: required-course planning assumes in-progress courses will pass.
Set<String> eligible = progressService.getEligibleRequiredCourseIds(record, prerequisites);

// {CSCI 270}: opt out of that assumption when only earned credit should count.
Set<String> earnedCreditEligible = progressService.getEligibleRequiredCourseIds(record, prerequisites, false);

// Single-course evaluation also assumes in-progress courses will pass.
CourseEligibility explanation = prerequisiteService.evaluate(record, "CSCI 310", List.of("CSCI 201"));
```

Every prerequisite in the design's flat list is required (AND). Completed and
transferred courses satisfy prerequisites. All eligibility functions assume
in-progress courses will pass by default: `PrerequisiteService.evaluate`,
`PrerequisiteService.getEligibleCourseIds`, and
`AcademicProgressService.getEligibleRequiredCourseIds`. Pass `false` to an explicit
boolean overload to count only earned credit. Course statuses are never changed.
All three recorded statuses exclude the course itself from being selected again.
Proposed eligible courses do not satisfy other proposed courses' prerequisites.

An explicitly empty prerequisite list means no prerequisites. Null metadata is
rejected, and courses missing from the catalog map are not returned as eligible.
The map must therefore contain only courses whose prerequisite metadata is known.
`getEligibleCourseIds` considers the entire supplied catalog;
`getEligibleRequiredCourseIds` intersects that result with unmet requirement
options. `getRemainingRequiredCourseIds` returns those options before checking
prerequisites, excluding courses already recorded.

These are candidate filters. They do not enforce offered terms, grades, units,
time conflicts, permissions, repeatability, prerequisite OR expressions, or
corequisites, which are absent from this prerequisite representation. A future
planner must choose the needed number of options per requirement and resolve
whether a shared option can count toward multiple requirements. Flattened
candidate sets alone do not certify degree completion.

## Verification

Run the focused domain/service tests with the test H2 database:

```powershell
cd backend
.\mvnw.cmd "-Dtest=AcademicRecordTest,PrerequisiteServiceTest,AcademicProgressServiceTest,CourseDataServiceTest" test
```

Validation: all 28 focused tests passed, with the backend compiled for Java 21.
The catalog tests use a disposable H2 database with Hibernate creating/dropping
the schema and Flyway disabled only for that test class. They verify catalog
loading, updates, orphan removal, invalid JSON, and imported prerequisite
relationships feeding academic progress filtering, including the default
in-progress policy and its explicit opt-out.

The full suite also boots the merged application, runs the Flyway migrations on
H2, validates the entity mappings, and imports the startup catalog. The previous
`Requirement` "Not a managed type" startup error is resolved by the JPA models.
Run `.\mvnw.cmd test` for the full suite; the MySQL-specific tests require the
disposable test database settings described in [database setup](../docs/database.md).

The catalog loader and its test use Jackson 3 packages and the Spring Boot 4
`DataJpaTest` package, consistent with the project's Spring Boot dependency.
See the [Spring Boot migration guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide).
