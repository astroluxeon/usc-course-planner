# Course Search — Implementation and Integration Notes

## Status and scope

The course search feature was confirmed working locally with a MySQL development database and four sample courses. It includes the Spring Boot search API, optional keyword/department/offered-term filters, and a React/TypeScript search page.

These notes describe the implementation developed on the course-search feature branch. Check the branch's current files when integrating; other teammates may have changed shared code since this setup was created.

The local setup is temporary. Integration with the team's database migrations, catalog import, and final authentication rules is still needed. No real USC catalog data is bundled by this feature.

## Files and responsibilities

Backend paths below are relative to `backend/src/main/java/com/astroluxeon/usccourseplanner/`.

| File | Responsibility |
| --- | --- |
| `controller/CourseController.java` | Exposes the course search GET endpoint. |
| `service/CourseSearchService.java` | Normalizes inputs, validates the term, queries the repository, and creates response DTOs. |
| `repository/CourseRepository.java` | Performs the filtered JPA query. |
| `model/Course.java` | Maps course data and offered terms to MySQL. |
| `dto/CourseSearchResult.java` | Defines the API response fields. |
| `config/LocalRepositoryConfig.java` | Under the `local` profile, excludes seven unfinished repositories so course search can run independently. |
| `config/LocalSecurityConfig.java` | Under the `local` profile, allows GET `/api/courses` without login; other requests require authentication. Allows error dispatches so API errors can be returned. |

Other backend files:

- `backend/src/main/resources/application-local.yaml`: local MySQL connection, port 8081, and local JPA/Flyway settings.
- `backend/mvnw`: execute permission was added so `./mvnw` can run.
- Existing `Term` enum: provides `FALL`, `SPRING`, and `SUMMER`. Use the package declared in the actual enum file when adjusting imports.

Frontend paths below are relative to `frontend/`.

| File | Responsibility |
| --- | --- |
| `src/types/Course.ts` | Shared course result, search filter, and term types. Imports must match the capital C exactly. |
| `src/services/apiClient.ts` | Shared JSON GET helper and HTTP error handling. |
| `src/services/courseApi.ts` | Constructs query parameters and requests `/api/courses`. |
| `src/pages/CourseSearchPage.tsx` | Search form, course results, loading/error/empty states, and clear-filters action. |
| `src/pages/CourseSearchPage.css` | Search page styles using the existing USC colors. |
| `src/routes/AppRoutes.tsx` | Adds `/courses` inside the existing `AppLayout`. |
| `vite.config.ts` | Proxies local `/api` requests to Spring Boot on port 8081. |

## API contract

```http
GET /api/courses
GET /api/courses?query=programming&department=CSCI&term=FALL
```

| Parameter | Required | Behavior |
| --- | --- | --- |
| `query` | No | Case-insensitive substring match against course ID, name, or description. Leading/trailing whitespace is removed. |
| `department` | No | Case-insensitive exact match, with leading/trailing whitespace removed. |
| `term` | No | One of `FALL`, `SPRING`, or `SUMMER`; input is trimmed and normalized to uppercase. |

- Missing or blank parameters do not restrict results.
- Supplied filters are combined with AND. Keyword matching across the three searchable fields uses OR.
- An omitted keyword returns all courses satisfying the remaining filters.
- Results are ordered by course ID. Offered terms are sorted by enum declaration order.
- No matches returns HTTP 200 with `[]`.
- An invalid nonblank term returns HTTP 400. Do not assume a particular error-body format.
- The keyword is a literal substring, not a regular expression or wildcard search.
- Results currently have no pagination.

Example successful response:

```json
[
  {
    "courseID": "CSCI-201",
    "courseName": "Software Development",
    "department": "CSCI",
    "units": 4.0,
    "description": "Object-oriented programming and application development.",
    "offeredTerms": ["FALL", "SPRING"]
  }
]
```

`units` is mapped as Java `BigDecimal` and sent as a JSON number. `description` may be null. The DTO intentionally excludes sections, prerequisites, student completion status, and other unrelated entity relationships.

The offered-term filter means a season such as FALL. It does not select a specific year/semester or confirm current section availability.

## Local setup

### Prerequisites and ports

- Java 21.
- MySQL 8, running locally.
- Node.js/npm compatible with the repository's frontend dependencies.
- The course-search branch checked out locally.

| Process | Local address |
| --- | --- |
| Course Planner Spring Boot backend | `http://localhost:8081` |
| Course Planner Vite frontend | Use the Local address printed by Vite, usually `http://localhost:5173` |
| Search page | Append `/courses` to the Vite address |
| Existing Assignment 3 Tomcat project | May continue using port 8080; it is a separate application. |

### Development database

The database and sample rows created in Workbench are local to the developer's machine. Git does not include them automatically. If the team's migrations already provide these tables, use that setup instead of this manual bootstrap.

For a fresh development setup, run in MySQL Workbench:

```sql
CREATE DATABASE IF NOT EXISTS usccourseplanner_dev;
USE usccourseplanner_dev;

CREATE TABLE IF NOT EXISTS courses (
    course_id VARCHAR(16) PRIMARY KEY,
    course_name VARCHAR(255) NOT NULL,
    department VARCHAR(8) NOT NULL,
    units DECIMAL(3,1) NOT NULL,
    description TEXT
);

CREATE TABLE IF NOT EXISTS course_terms (
    course_id VARCHAR(16) NOT NULL,
    term ENUM('FALL', 'SPRING', 'SUMMER') NOT NULL,
    PRIMARY KEY (course_id, term),
    CONSTRAINT fk_course_terms_course
        FOREIGN KEY (course_id) REFERENCES courses(course_id)
);
```

`IF NOT EXISTS` does not reconcile an existing table with this schema. Check existing definitions before using them.

Run the following inserts once in an empty development catalog. These are illustrative test values, including the offered terms, not verified USC catalog information:

```sql
INSERT INTO courses
    (course_id, course_name, department, units, description)
VALUES
    ('CSCI-103', 'Introduction to Programming', 'CSCI', 4.0,
     'An introduction to programming fundamentals.'),
    ('CSCI-201', 'Software Development', 'CSCI', 4.0,
     'Object-oriented programming and application development.'),
    ('CSCI-270', 'Introduction to Algorithms', 'CSCI', 4.0,
     'Algorithm design and analysis.'),
    ('MATH-225', 'Linear Algebra and Linear Differential Equations', 'MATH', 4.0,
     'Matrices, vector spaces, and differential equations.');

INSERT INTO course_terms (course_id, term)
VALUES
    ('CSCI-103', 'FALL'), ('CSCI-103', 'SPRING'),
    ('CSCI-201', 'FALL'), ('CSCI-201', 'SPRING'),
    ('CSCI-270', 'FALL'),
    ('MATH-225', 'FALL'), ('MATH-225', 'SPRING'),
    ('MATH-225', 'SUMMER');
```

Expected totals: four rows in `courses`, eight rows in `course_terms`. Repeating the inserts will produce duplicate-key errors; they are not a migration or an idempotent seed script.

### Backend configuration and startup

`backend/src/main/resources/application-local.yaml` should contain:

```yaml
server:
  port: 8081

spring:
  datasource:
    url: jdbc:mysql://localhost:3306/usccourseplanner_dev
    username: ${DB_USERNAME:root}
    password: ${DB_PASSWORD}
  jpa:
    hibernate:
      ddl-auto: none
  flyway:
    enabled: false
```

`server` and `spring` are separate top-level keys. Adjust the MySQL host/port to your local installation. Keep passwords out of committed files.

From the repository root, in a macOS zsh terminal, run these commands one at a time:

```bash
cd backend
export DB_USERNAME=root
read -s "DB_PASSWORD?MySQL password: "
export DB_PASSWORD
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

After the `read` command, type the MySQL password and press Enter. Typing is hidden. Use your own username if it is not `root`. Environment variables must be set in the terminal that starts the backend and must be set again in a new session.

If necessary, run `chmod u+x mvnw` once to enable wrapper execution.

Leave this terminal running. Successful startup should report Tomcat on port 8081 and `Started UsccourseplannerApplication`. A trailing Maven `BUILD SUCCESS` by itself is not proof that the application started.

Direct API check: `http://localhost:8081/api/courses`.

### Frontend startup

The Vite configuration should retain the React plugin and include:

```ts
server: {
  proxy: {
    '/api': {
      target: 'http://localhost:8081',
      changeOrigin: true,
    },
  },
},
```

In a second terminal, from the repository root:

```bash
cd frontend
npm ci
npm run dev
```

`npm ci` is needed on initial setup and after dependency/lockfile updates; it is not needed for every restart. Leave Vite running and visit its printed Local address with `/courses` appended. If port 5173 is occupied, Vite may use another port.

Restart Vite after proxy/configuration changes. Restart Spring Boot after backend changes when debugging to ensure the current code is running. Control+C stops the process running in that terminal, not a server in another terminal.

## Verification

The developer confirmed the backend filters and the frontend search worked locally with the sample database. Build/lint/test results are not recorded in these notes; run the checks on the current branch before merging.

| Request query | Expected result with sample data |
| --- | --- |
| No filters | All four courses |
| `query=programming` | CSCI-103 and CSCI-201 |
| `department=MATH` | MATH-225 |
| `department=CSCI&term=SUMMER` | Empty list |
| `query=270&term=FALL` | CSCI-270 |
| `query=PROGRAMMING&department=csci&term=fall` | CSCI-103 and CSCI-201 |
| `term=WINTER` | HTTP 400 |

Check initial loading, clear filters restoring all results, no-match feedback, and an error message when the backend is unavailable. The page cancels obsolete requests when filters change or it unmounts.

Frontend checks, from `frontend/`:

```bash
npm run build
npm run lint
```

Run the team's backend tests with the appropriate test database/profile. The manually created development database is not an automated test fixture.

## Team integration work

1. **Shared schema and migrations:** align entity/table/column names with the database owner's work. Local Flyway is disabled and JPA does not create tables. Use a clean development database when adopting the team's migrations, or agree on a migration baseline rather than pointing migrations blindly at manually created tables.
2. **Catalog loading:** replace the sample rows with data from the team's catalog import. The search implementation reads the database; it does not call the Schedule of Classes API itself.
3. **Other models/repositories:** remove `LocalRepositoryConfig` or update the local setup when their mappings are ready. Currently it excludes AcademicRecord, Plan, Preferences, RecordCourse, Requirement, Section, and User repositories. Services needing these repositories will not function with those exclusions.
4. **Authentication:** reconcile the local GET permission with the final security rules. `LocalSecurityConfig` is development-only. If a teammate adds another security filter chain, coordinate its matching/order with this configuration.
5. **Navigation:** the feature route is `/courses`. The existing “Preferences and course search” link previously led to a separate placeholder Preferences page. Connect the intended navigation to `/courses`, or agree on combining the screens. A working direct route does not establish that navigation has been updated.
6. **Deployment:** the Vite proxy only handles local development. Configure production API routing/base URLs and any required cross-origin rules with the deployment owner.
7. **Scale:** add pagination or result limits before loading a large catalog. Current requests return all matches. Evaluate query performance against the real catalog.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Preferences heading appears without search controls | Open `/courses` on the Vite server; check the route, navigation link, and feature branch. |
| Search UI shows HTTP 404 | Check `http://localhost:8081/api/courses` directly, the controller mapping, the frontend request path, and proxy target. Port 8080 may belong to Assignment 3. |
| Browser says site cannot be reached | Confirm the correct server started and remains running on the requested port. |
| Hibernate cannot determine the dialect | Find the earlier database connection error. Check MySQL, DB_PASSWORD, username, database name, and active profile. A dialect setting does not fix a failed connection. |
| `Not a managed type: ...User` | Verify the local profile and temporary repository configuration; an unfinished model's repository may be getting initialized. |
| Backend requires generated login | Confirm the local profile and local security configuration. Do not put the generated password in frontend code. |
| `./mvnw` not found | Run the wrapper from `backend`, not `frontend`. |
| Vite/plugin module not found | Run `npm ci` from `frontend`. |
| `Course.ts` differs from `course.ts` only in casing | Use the exact tracked filename capitalization in every import. |

