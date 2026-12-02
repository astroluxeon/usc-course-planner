# USC Course Planner Frontend

React and TypeScript application with scheduling preferences and a plan calendar with
conflicts and course alternatives. Other feature screens are still being connected.

## Run locally

```sh
npm install
npm run dev
```

Start the backend on port 8080 with the shared database configuration; the optional
`dev` profile loads sample accounts and plans. Vite proxies `/api` to the backend,
so session and CSRF cookies use the frontend's host for both `localhost` and `127.0.0.1`.
An optional `VITE_API_BASE_URL` overrides the API base for deployments.
If port 8080 is occupied, set the backend's `SERVER_PORT` to another port and
set `API_PROXY_TARGET` in Vite's terminal to its URL before running `npm run dev`.
See [database setup](../docs/database.md) for datasource environment variables.

```sh
npm run build
npm run lint
npm run preview
```

## Structure

```text
frontend/
  public/                   Static assets served without processing
  src/
    assets/                 Imported images and other bundled assets
    components/
      academic-record/      STARS upload and degree progress placeholders
      auth/                 Login and registration form placeholders
      common/               Loading and error placeholders
      courses/              Course search and result placeholders
      layout/               Shared header, navigation, and page layout
      plans/                Saved plan and calendar placeholders
      preferences/          Scheduling preference form placeholder
    context/                Authentication state placeholder
    hooks/                  Authentication hook placeholder
    pages/                  Screen components
    routes/                 Route definitions
    services/               Backend API module placeholders
    types/                  Domain type placeholders and backend enum unions
    utils/                  Academic term helper placeholder
    App.tsx                 Application root and router provider
    main.tsx                React entry point
    index.css               Minimal shared styles
  index.html
  vite.config.ts
  tsconfig*.json
```

## Routes

| URL | Screen |
| --- | --- |
| `/` | Home and saved schedules |
| `/login` | Login |
| `/register` | Registration |
| `/stars` | STARS upload and degree tracking |
| `/preferences` | Scheduling preferences |
| `/courses` | Course search by keyword, department, and offered term |
| `/plans/:planId` | Generated or saved schedule calendar |
| Other URLs | Page not found |

The preferences form reads, saves, and resets the signed-in student's preferences.
Guests keep preferences in sessionStorage for the current tab. Plan checks require a
signed-in session and CSRF token. `/plans/sample` shows the labeled sample plan until
plan generation supplies a plan in sessionStorage under `plan:<planId>`; alternative
swaps trigger another conflict check. Login/registration UI and saved-plan loading
remain separate integration work. The backend authentication API is available.
