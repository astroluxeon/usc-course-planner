# Backend feature cohesion and frontend integration

The backend uses one session/security configuration, one Flyway schema, and the same
catalog and per-user academic records across search, preferences, generation, checking,
and saved schedules. All writes require the CSRF cookie/header pair documented in
[API conventions](api-conventions.md). Student IDs always come from the session.

## Feature and API map

| Feature | API | Behavior |
| --- | --- | --- |
| Accounts | `/api/auth/register`, `/login`, `/me`, `/logout`, `/csrf` | Session login, registration, CSRF bootstrap, logout; JSON errors |
| Search | `GET /api/courses` | Public search with query, department, and season filters |
| Course details | `GET /api/courses/{courseCode}` | Catalog code/title/units/description, prerequisites, tags, and sections |
| Section choices | `GET /api/courses/{courseCode}/sections?term=SPRING&year=2027` | Public, optional season/year filters; current section numbers and meetings |
| Supported semesters | `GET /api/courses/terms` | Current/next semesters with imported section data; `termCode`, `term`, `year`, and `sectionCount` |
| Upload | `POST /api/academic-record/stars` | Parse PDF, atomically replace the owner's SQL record and saved report |
| Saved report | `GET /api/academic-record/stars` | Original parsed report with totals, grades, attempts, wording, warnings; 204 before upload |
| Planner record | `GET /api/academic-record` | Normalized courses/statuses and unmet requirements, including decimal units and unit minima; 204 before a record exists |
| Eligibility | `GET /api/academic-record/eligibility?courseId=CSCI%20310` | Recorded status, eligibility, and missing prerequisites; 404 if record/course is absent |
| Preferences | `GET`, `PUT`, `DELETE /api/preferences` | Per-user persistent limits, hours, days off, unavailable times, preferred/excluded courses |
| Generate | `POST /api/plans/generate` | Uses the student's persisted STARS record, preferences, and current catalog |
| Check | `POST /api/plans/check` | Catalog resolution, conflicts/preferences, and recorded-course/prerequisite checks |
| Save | `POST /api/plans` | Create one term's saved schedule from current section IDs; returns 201 and Location |
| List/reload | `GET /api/plans`, `GET /api/plans/{id}` | Only the session owner's schedules; foreign IDs return 404 |
| Most recent | `GET /api/plans/current` | Most recently updated saved schedule, or 204 |
| Edit | `PUT /api/plans/{id}` | Replace name/term/sections after validating the entire request |
| Remove section | `DELETE /api/plans/{id}/sections/{sectionId}` | Remove only the plan link; return the updated schedule and checks |
| Delete plan | `DELETE /api/plans/{id}` | Delete only that owner's plan; return 204 |

Course codes in paths may be URL encoded. Input matching is case insensitive; catalog
responses use the stored spelling. The bundled importer normalizes codes to uppercase;
matching also works with mixed-case suffixes stored by other catalog sources. Preferences
use their normalized uppercase format, and generation resolves them to catalog IDs.

Eligibility assumes in-progress coursework will pass by default. Set
`assumeInProgressCompleted=false` on the eligibility query to require earned credit.
Newly selected courses in the same schedule do not count as earned prerequisites.
Checks flag courses already recorded and warn when no STARS record is available.

## Generate, save, and reload

Generation remains a preview. It does not create a saved plan automatically:

```json
POST /api/plans/generate
{"startTerm":20271}
```

Only one published semester is supported. The compatibility field `numTerms` may be
omitted or set to 1; larger counts return 400. The frontend uses the supported-semester
endpoint instead of guessing a future term or offering a year input. Flatten the
generated courses' `sectionIds` strings into integer IDs and submit that schedule:

```json
POST /api/plans
{"name":"Spring 2027 draft","term":"SPRING","year":2027,"sectionIds":[29940,29950]}
```

The response has `id`, `name`, `term`, `year`, `totalUnits`, `updatedAt`, `needsReview`,
`sections`, and `check`. Each section includes `sectionId`, `courseCode`, `type`,
`term`, `year`, `instructor`, `capacity`, and meetings (`day`, `start`, `end`, `location`).
`check` follows the existing plan-check response contract. It is recomputed against
current catalog data and saved preferences on reload. Units count each course once,
including when both its lecture and lab are selected.

Saved plans are editable drafts: time/preference/prerequisite conflicts are reported
in `check`, rather than preventing a student from keeping a draft. Unknown sections,
duplicate section IDs, multiple sections of the same course/type, and sections from
the wrong term/year are rejected. A failed replacement leaves the previous plan intact.
An empty `sectionIds` list is a valid draft. Removing a section leaves its catalog row intact.
The checker also validates component completeness against the catalog using the same
one-section-per-type rule as generation. Missing components produce the ERROR issue
`MISSING_SECTION_COMPONENT`; invalid term/course/section combinations produce
`INVALID_SECTION_SELECTION`. A partially edited saved draft can remain stored, but its
`check.valid` is false. The section picker requires all listed components before Apply.
New plan checks send optional `term` and `year` together to make this validation explicit;
older requests with selected catalog IDs infer the semester from those sections.

Catalog changes remove obsolete selections and set `needsReview`. The flag remains
until an explicit `"reviewed":true` is included in a valid PUT request; a normal
save does not silently acknowledge a catalog change.

## Scheduling and catalog limits

- Unavailable times are hard constraints. Section fitting never relaxes them into
  an unattendable assignment. Days off and preferred hours may be relaxed, with a warning.
- Generation, creation, updates, course-section choices, and schedule previews are
  restricted to the current semester and its immediate successor, with section data
  loaded. Imported distant-future or past rows do not make those terms selectable.
  Older saved plans remain in SQL and can still be deleted, but are omitted from the
  current schedule list and cannot be opened as supported previews.
- Courses without published sections, satisfied prerequisites, or a complete conflict-free
  assignment are not shown as tentative future suggestions. Warnings explain omissions.
- `CURRENT_ACADEMIC_TERM` can set the current USC term code at deployment (e.g. `20263`).
  The default 0 uses Los Angeles season windows: January-May spring, June-July summer,
  August-December fall. Set the override around actual USC session boundaries when
  those differ. A semester becomes available only when its SOC catalog has been imported;
  the endpoint does not poll USC or invent unpublished schedule data.
- Prerequisites use the design's flat AND lists. This is an advisory planner, not
  the registrar's enrollment engine or a full interpreter of every STARS rule.
- Unsupported STARS requirements retain their wording and warnings and remain
  unresolved obligations; see [STARS parsing](stars-parsing.md). Current catalog
  coverage and importer rules are documented in [catalog updates](catalog-updates.md).

## Frontend workflow

The React frontend restores the session on load and uses the shared CSRF client
for writes. The STARS page reloads the parsed report and reads the normalized
record for the planner's remaining requirements. Course details expose catalog
sections and prerequisite eligibility. Schedule previews use the live plan check
after section changes. The schedule list reloads saved schedules, including the
most recently updated schedule, and the editor supports catalog review.

See the [frontend README](../frontend/README.md) for routes and local setup.

Course credit comparisons ignore case consistently, including older mixed-case STARS
record IDs. New imports use a case-insensitive catalog query rather than identifier
lookup, avoiding MySQL returning a caller-spelled identifier. Reuploads reuse existing
case-equivalent record rows rather than deleting/reinserting the primary key. No schema
migration or record reset is required. Eligibility UI labels recorded courses separately
from genuinely missing prerequisites.

## Validation

`BackendCohesionIntegrationTest` exercises registration, synthetic PDF upload,
normalized record and eligibility, preferences, generation, saving, reload, editing,
section removal, deletion, ownership/CSRF, invalid replacement, mixed-case suffixes,
and catalog cancellation/review. It runs with the real Flyway schema and repositories.
Set `COHESION_TEST_DATABASE_URL`, `COHESION_TEST_DATABASE_USER`, and
`COHESION_TEST_DATABASE_PASSWORD` to repeat it on an isolated MySQL test database;
otherwise it uses its own H2 database. Use a dedicated test database because it imports
a sample catalog and creates test accounts/schedules.

Integration-branch verification: the clean backend suite passed all 345 tests with
zero failures, errors, or skips, including the existing real MySQL schema/mapping tests
and all 11 cross-feature workflows directly on MySQL. Regression coverage includes
legacy mixed-case credit, repeated uploads without primary-key collisions, missing
components, one-semester enforcement, published/current semester filtering, historical
plan retention, and semester boundary configuration. Frontend build/lint and backend
packaging passed. Eight component/API regression checks against the packaged app with
the full 4,241-course / 8,223-section catalog verified the original failures and the
one-semester UI, including the no-data empty state. These are component tests using
the live API, not visual browser verification. This branch contains copies of master
and the frontend feature for integration; neither source branch was changed.
