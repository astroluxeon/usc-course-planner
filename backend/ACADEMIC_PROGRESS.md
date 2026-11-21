# Academic progress and prerequisites

This feature consumes an `AcademicRecord` after STARS parsing. The parser, catalog
`Course` class, controllers, repositories, database mappings, and plan generation
remain separate work. The models here are domain objects, not JPA entities.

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

## Catalog and planner contract

`PrerequisiteService` accepts a course ID and its prerequisite IDs. This matches
the design's `Course.courseID` and `Course.prerequisiteCourseIDs` without needing
to implement or modify `Course` yet. A future catalog caller can construct a
`Map<String, List<String>>` from those fields.

```java
AcademicRecord record = new AcademicRecord("Computer Science", null,
        List.of(new RecordCourse("CSCI-104", CourseStatus.COMPLETED),
                new RecordCourse("CSCI-201", CourseStatus.INPROGRESS)),
        List.of(new Requirement(RequirementType.MAJOR, "Core", 1,
                List.of("CSCI-270", "CSCI-356"))));

Map<String, List<String>> prerequisites = Map.of(
        "CSCI-270", List.of("CSCI-104"),
        "CSCI-356", List.of("CSCI-201"));

PrerequisiteService prerequisiteService = new PrerequisiteService();
AcademicProgressService progressService = new AcademicProgressService(prerequisiteService);

// {CSCI-270, CSCI-356}: required-course planning assumes in-progress courses will pass.
Set<String> eligible = progressService.getEligibleRequiredCourseIds(record, prerequisites);

// {CSCI-270}: opt out of that assumption when only earned credit should count.
Set<String> earnedCreditEligible = progressService.getEligibleRequiredCourseIds(record, prerequisites, false);

// Single-course evaluation also assumes in-progress courses will pass.
CourseEligibility explanation = prerequisiteService.evaluate(record, "CSCI-356", List.of("CSCI-201"));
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

Run the focused domain/service tests independently of the unfinished application's
database configuration:

```powershell
cd backend
.\mvnw.cmd "-Dtest=AcademicRecordTest,PrerequisiteServiceTest,AcademicProgressServiceTest" test
```

Validation: all 20 focused tests passed, with the backend compiled for Java 21.
The full suite ran 21 tests; only the existing `contextLoads` test errored because
the application's datasource is not configured (`Failed to determine a suitable
driver class`). No database or application startup configuration was changed.
