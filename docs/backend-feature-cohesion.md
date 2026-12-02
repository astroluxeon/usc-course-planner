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
{"startTerm":20271,"numTerms":1}
```

For a generated term, flatten its courses' `sectionIds` strings into integer IDs and
submit one saved schedule for that term:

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

Catalog changes remove obsolete selections and set `needsReview`. The flag remains
until an explicit `"reviewed":true` is included in a valid PUT request; a normal
save does not silently acknowledge a catalog change.

## Scheduling and catalog limits

- Unavailable times are hard constraints. Section fitting never relaxes them into
  an unattendable assignment. Days off and preferred hours may be relaxed, with a warning.
- A term with no loaded section data gets `SECTION_DATA_UNAVAILABLE`, with empty
  section IDs for that course. These are tentative academic suggestions, not saved
  registered sections. Load the relevant term catalog before selecting its sections.
- Prerequisites use the design's flat AND lists. This is an advisory planner, not
  the registrar's enrollment engine or a full interpreter of every STARS rule.
- Unsupported STARS requirements retain their wording and warnings and remain
  unresolved obligations; see [STARS parsing](stars-parsing.md). Current catalog
  coverage and importer rules are documented in [catalog updates](catalog-updates.md).

## Frontend handoff

At audit time, PR #9 (`feature/frontend`) is the only unmerged feature branch and
changes only frontend files. Its prototype contracts still need integration:

- It sends `{academicRecordId, preferences}` to generation; the backend accepts
  `{startTerm, numTerms}` and loads the signed-in user's record/preferences itself.
- Its upload result type is a flattened academic record; upload returns `StarsReport`,
  while the normalized record is available from `GET /api/academic-record`.
- Its plan type and save request differ from the saved-schedule contract above.
- Prototype search filters beyond query/department/term are not supported search parameters.

The UI branch must adapt these calls/types while preserving the session/CSRF client,
the saved-report reload behavior, and the newly added warning kinds. Do not merge the
prototype UI contracts over working backend contracts without that integration.

The current master frontend still contains authentication/forms, progress display,
saved-plan list/card, and generation-to-schedule wiring placeholders. Those are UI
implementation work; the corresponding backend operations are available through the API.

## Validation

`BackendCohesionIntegrationTest` exercises registration, synthetic PDF upload,
normalized record and eligibility, preferences, generation, saving, reload, editing,
section removal, deletion, ownership/CSRF, invalid replacement, mixed-case suffixes,
and catalog cancellation/review. It runs with the real Flyway schema and repositories.
Set `COHESION_TEST_DATABASE_URL`, `COHESION_TEST_DATABASE_USER`, and
`COHESION_TEST_DATABASE_PASSWORD` to repeat it on an isolated MySQL test database;
otherwise it uses its own H2 database. Use a dedicated test database because it imports
a sample catalog and creates test accounts/schedules.

Audit verification: the clean backend suite passed all 336 tests, with zero failures,
errors, or skips (including the existing real MySQL schema/mapping tests). All seven
cross-feature workflow tests also passed directly on MySQL. Frontend build/lint and
backend packaging passed. A live packaged-app run with the full 4,241-course /
8,223-section catalog passed synthetic upload, normalized record, preferences,
generation, save/reload, edit/delete, and logout over HTTP. No visual UI verification
was performed, and the UI feature branch was not merged.
