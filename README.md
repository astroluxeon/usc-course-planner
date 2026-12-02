# USC Course Planner

The backend integrates session authentication, the course catalog/search, STARS upload
and SQL persistence, academic eligibility, preferences, plan generation/checking, and
saved schedules. See the [backend API and frontend handoff](docs/backend-feature-cohesion.md)
for the complete workflow and the remaining frontend integration work.

## Run locally

Use Java 21, MySQL, and Node.js/npm. Follow [database setup](docs/database.md) to create
an empty `usc_course_planner` database and its application account. Flyway creates the
schema and Hibernate validates it. Use a fresh database when moving from the old manual
`courses` / `course_terms` setup; that schema does not match the shared catalog model.

Set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and
`SPRING_DATASOURCE_PASSWORD` for your database. Defaults and account setup are documented
in the database guide. The old `DB_USERNAME` / `DB_PASSWORD` overrides are no longer used.

From `backend/`, run:

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'
```

On macOS/Linux, use `./mvnw` instead. The backend uses port 8080 by default; all database,
Flyway, Hibernate, repository, and security settings come from the shared configuration.
The optional `dev` profile adds sample accounts, academic records, preferences, and plans.
Without `dev`, the startup catalog loader still imports the bundled catalog by default.

In a second terminal, from `frontend/`:

```sh
npm ci
npm run dev
```

Open the printed Vite address with `/courses` appended, usually
`http://localhost:5173/courses`, or select **Course search** in the navigation.
The development proxy forwards `/api` to `http://localhost:8080` by default.
For another backend port, set `API_PROXY_TARGET` in Vite's terminal before starting it.
The optional `local` backend profile uses port 8081; pair it with
`API_PROXY_TARGET=http://localhost:8081`. `VITE_API_BASE_URL` remains available for deployments.
The proxy is for local development; production needs its own API routing.

## Search API

```http
GET /api/courses
GET /api/courses?query=programming&department=CSCI&term=SPRING
```

| Parameter | Behavior |
| --- | --- |
| `query` | Case-insensitive literal substring of course code, title, or description. |
| `department` | Case-insensitive exact department match. |
| `term` | FALL, SPRING, or SUMMER, derived from catalog sections. |

Filters are optional, trimmed, and combined with AND. Blank filters are ignored.
Results are sorted by course code; courses and offered terms are deduplicated.
No matches returns `200` with `[]`. Invalid terms return `400` with an `error` message,
following the [shared API conventions](docs/api-conventions.md).
Search is public; the remaining authentication and CSRF rules use the shared security chain.

```json
[
  {
    "courseID": "CSCI 103L",
    "courseName": "Introduction to Programming",
    "department": "CSCI",
    "units": 4,
    "description": "Fundamental concepts of algorithmic thinking and programming in C++.",
    "offeredTerms": ["SPRING"]
  }
]
```

The DTO excludes entity relationships and student status. Description may be null.
Offered-term filtering selects a season, without selecting a year or checking available seats.

## Validation

From `backend/`, run `.\mvnw.cmd test` (or `./mvnw test`).
`CourseSearchIntegrationTest` boots the `local` profile with a disposable H2 database,
runs the real Flyway migrations, validates the schema, imports the startup catalog,
and exercises the HTTP API and shared authentication rules. It covers normalized and
combined filters, description/code matching, blank filters, term matching, literal
wildcard characters, duplicate prevention, empty results, and JSON errors.
The optional MySQL migration/mapping tests use the test database variables in the database guide.

Tests use the small seven-course SPRING 2027 fixture below. Normal startup imports
the generated Spring 2027 catalog (4,241 courses and 8,223 sections).

| Query | Expected result |
| --- | --- |
| No filters | Seven courses |
| `query=programming` | CSCI 103L |
| `department=CSCI&term=SPRING` | Six courses |
| `term=FALL` | Empty list |
| `term=WINTER` | HTTP 400 with JSON error |

From `frontend/`, run `npm run build` and `npm run lint`.
For UI testing, check loading, combined filters, clear filters, no-match feedback, and
backend-unavailable feedback at `/courses`. The page cancels obsolete requests.

## Remaining feature work

The frontend UI and its API wiring remain in progress on `feature/frontend` (PR #9).
The backend handoff document records contract differences that need resolving before
merging that branch. Search currently returns all matches without pagination.
