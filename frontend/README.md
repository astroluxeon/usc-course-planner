# USC Course Planner Frontend

React and TypeScript application scaffolded with Vite. React Router connects the placeholder screens.

## Run locally

```sh
npm install
npm run dev
```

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
| `/preferences` | Preferences and course search |
| `/plans/:planId` | Generated or saved schedule calendar |
| Other URLs | Page not found |

The application currently renders headings and navigation. Feature components return `null`; API modules, hooks, context, utilities, and domain types are placeholders. There are no backend requests or authentication guards yet. The enum type unions match the backend. Define request and response types when implementing the corresponding backend endpoints.
