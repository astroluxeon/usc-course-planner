# API conventions

Every backend endpoint follows these rules, so the frontend can use one API client
and handle errors one way. If your feature needs an exception, raise it in the group chat first.

## Basics

- Base path: **`/api`**. Group by feature: `/api/auth`, `/api/courses`, `/api/preferences`,
  `/api/academic-record`, `/api/plans`.
- Request and response bodies are **JSON** (`Content-Type: application/json`). The STARS upload is
  the one exception: `multipart/form-data` with a `file` part.
- JSON field names are **camelCase** (`minUnits`, `courseCode`, `sectionId`).
- Plural nouns for collections, IDs in the path: `GET /api/plans`, `GET /api/plans/{id}`,
  `DELETE /api/plans/{id}/sections/{sectionId}`.
- Optional filters are query parameters: `GET /api/courses?query=programming&term=FALL`.

## Logged-in user

- Session cookie (`JSESSIONID`) set by `/api/auth/login` and `/api/auth/register`; see the auth PR.
- Every `POST`, `PUT`, `PATCH` and `DELETE` must send the `XSRF-TOKEN` cookie value in an
  `X-XSRF-TOKEN` header. Call `GET /api/auth/csrf` once when the app loads.
- **Never accept a user ID from the client.** Get it with `currentUserService.requireUserId()` and
  query with it. For a row looked up by its own ID, call `currentUserService.requireOwner(row.getUserId())`
  or use a repository method that includes the user ID (`planRepository.findByIdAndUserId(id, userId)`).
- Public without login: the auth endpoints and `GET /api/courses/**`.

## Status codes

| Code | When | Body |
|---|---|---|
| 200 OK | Successful `GET`, or `PUT`/`PATCH` that returns the updated object | the object or list |
| 201 Created | `POST` that created something | the created object (with its `id`) |
| 204 No Content | Plan deletion, logout, or a missing optional saved record/current plan | none |
| 400 Bad Request | Invalid input: failed validation, bad JSON, unknown enum value (`?term=WINTER`), out-of-range numbers | error |
| 401 Unauthorized | Not logged in, or wrong email/password | error |
| 403 Forbidden | Logged in, but the row belongs to someone else; missing CSRF token | error |
| 404 Not Found | The ID doesn't exist | error |
| 409 Conflict | Duplicate (email taken) or a database constraint failed | error |
| 413 Payload Too Large | STARS file over the size limit | error |
| 500 Internal Server Error | A bug; details go to the server log, not the client | Spring Boot's default body |

An empty search result is `200` with `[]`, not `404`.

## Error format

Every 4xx error, from every endpoint, has exactly this body:

```json
{ "error": "minUnits must be between 8 and 22, got 23" }
```

- One human-readable sentence that the frontend can show as-is.
- No stack traces, SQL or class names.
- Several validation errors are joined with `"; "`, sorted by field: `"email: must not be blank; password: size must be between 8 and 72"`.

`web/GlobalExceptionHandler` produces this for you, so controllers usually don't catch anything:

| Throw this | Response |
|---|---|
| `new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found")` | 404 `{"error": "Plan not found"}` |
| `new IllegalArgumentException("...")` (e.g. from `Preferences.setUnitLimits`) | 400 with the message |
| `@Valid` failure on a request body | 400 listing each field |
| Unknown enum in a query/path parameter | 400 `{"error": "term must be one of FALL, SPRING, SUMMER"}` |
| Database unique/foreign key violation | 409 `{"error": "Request conflicts with existing data"}` |
| STARS file over 10 MB | 413 `{"error": "File is too large"}` |

There's no catch-all handler on purpose. A feature can add its own `@RestControllerAdvice(assignableTypes = ...)`
for its own exceptions, like `PreferencesExceptionHandler`, and a global `Exception` handler would take
those over. Truly unexpected errors get Spring Boot's default 500 response. If your advice must win over
the global one for the same exception type, put `@Order(Ordered.HIGHEST_PRECEDENCE)` on it.

The Java type is `web.ApiError` (`ApiError.of("message")`) if you need to build one yourself.

## Shared value formats

| Value | Format | Example |
|---|---|---|
| User ID | UUID string | `"11111111-1111-4111-8111-111111111111"` |
| Course code | `DEPT NUM` with one space, uppercase, lab letter kept | `"CSCI 201"`, `"CSCI 103L"` |
| Section ID | USC section number (integer) | `29930` |
| Term | `term` + `year` fields | `{"term": "SPRING", "year": 2027}` |
| Day of week | Java `DayOfWeek` names | `"MONDAY"` … `"SUNDAY"` |
| Time of day | 24-hour `HH:mm` | `"14:00"` |
| Timestamp | ISO-8601, UTC | `"2027-01-10T18:30:00"` |
| Units | catalog units are integers; recorded course units and preference limits can be decimals | `4`, `0.5`, `12.0` |
| Enums | exactly the Java names | `SectionType`: `LECTURE`, `DISCUSSION`, `LAB`, `QUIZ`; `CourseStatus`: `COMPLETED`, `INPROGRESS`, `TRANSFERRED`; `RequirementType`: `GE`, `MAJOR`, `MINOR`, `ELECTIVE`; `CoursePreference`: `PREFERRED`, `EXCLUDED` |

These match `frontend/src/types/enums.ts`. Add `CoursePreference` there when the preferences page needs it.

The complete endpoint map, saved-plan request/response contract, and frontend integration
notes are in [backend feature cohesion](backend-feature-cohesion.md). Deleting a section
from a saved plan returns 200 with the updated plan and checks; deleting the plan returns 204.

## Request and response objects

- Controllers return **DTOs** (Java `record`s), not entities. Entities have lazy relationships and
  would leak fields like `passwordHash`.
- Put DTOs next to the controller that uses them, e.g. `controller/dto/PlanResponse.java`.
- Validate request DTOs with Jakarta annotations (`@NotBlank`, `@Min(8)`, `@Max(22)`) and `@Valid`.

Example: a saved plan

```json
{
  "id": 42,
  "name": "Spring 2027 draft",
  "term": "SPRING",
  "year": 2027,
  "totalUnits": 8,
  "updatedAt": "2027-01-10T18:30:00Z",
  "sections": [
    {
      "sectionId": 29930,
      "courseCode": "CSCI 201",
      "type": "LECTURE",
      "instructor": "TBA",
      "meetings": [
        { "day": "TUESDAY", "start": "14:00", "end": "15:50", "location": "SGM 101" }
      ]
    }
  ]
}
```
