# USC Course Planner Frontend

React and TypeScript frontend for the USC course catalog, STARS academic records,
scheduling preferences, and saved schedules.

## Run locally

Use Java 21, Node.js 24 with npm, and a running MySQL instance. Follow the
[database setup guide](../docs/database.md) to create the local database and application user.
From the repository root, start the backend in one terminal.

```sh
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

On Windows PowerShell, use `.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'`.
Wait for Spring Boot to start on port 8080 and load the catalog. Leave that terminal
running. From the repository root in a second terminal, start Vite.

```sh
cd frontend
npm ci
npm run dev
```

Open `http://localhost:5173`. Vite forwards `/api` to port 8080. If the backend uses
port 8081, restart Vite with `API_PROXY_TARGET=http://localhost:8081 npm run dev`.
In PowerShell, set `$env:API_PROXY_TARGET = 'http://localhost:8081'` before running
`npm run dev`. For deployments, `VITE_API_BASE_URL` can override the API base.

## Routes

| URL | Screen |
| --- | --- |
| `/` | Home and saved schedules |
| `/login` | Login |
| `/register` | Registration |
| `/stars` | STARS upload and degree tracking |
| `/preferences` | Scheduling preferences |
| `/courses` | Course search by keyword, department, and offered term |
| `/courses/:courseCode` | Catalog details, section offerings, and eligibility |
| `/plans/new` | Build a schedule by choosing catalog sections |
| `/plans/generate` | Generate, edit, and save one published semester's schedule |
| `/plans/:planId` | Reload, edit, review, or delete a saved schedule |
| Other URLs | Page not found |

Guests can browse the catalog and keep preferences for the current tab. Sign in to
upload a STARS report, check eligibility, sync preferences, and manage schedules.

To generate a schedule, upload a STARS PDF and select one of the published semesters
offered by the backend. Only the current semester and the next semester are eligible,
and only after their section data has been imported. There are no multi-semester or
unpublished future previews. The generator only returns courses with assigned sections.
Choose a section for every listed component (lecture, lab, discussion, quiz) before
applying a manual selection. A saved schedule that loses a component is marked as
an incomplete draft by the live checker until its selections are repaired.
You can also start a manual schedule from the home page or a course detail page.
