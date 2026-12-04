# End-to-End Test Report — 2026-12-03

**Tester:** Zoe (Person 1 – Database)
**Build:** `master` as of 2026-12-03, run locally with the `dev` profile
**Environment:** Windows, JDK 21, Node 24, MySQL 8 (local), frontend on `localhost:5173`, backend on `localhost:8080`

## Summary

| Area | Status |
|---|---|
| Automated test suite (`mvnw clean test`, MySQL tests enabled) | ✅ 345 tests, 0 failures |
| Backend startup, Flyway migrations, catalog import | ✅ |
| Frontend (guest mode, search, auth, STARS upload) | ✅ |
| STARS upload – valid and invalid files | ✅ |
| Database verification (`verify_db.sql`) | ✅ |
| Preferences → generate → save → edit/delete plans | ⏳ Not tested yet |

## 1. Backend startup

- Flyway applied V1–V5 and the repeatable dev seed; every `success = 1`.
- Catalog import (`catalog-spring-2027.json`): 4241 courses, 8223 sections, 9706 meeting times.
- Known issue: the dev seed's section IDs (29901, 29905, 29910, 29911, 29930, 29940, 64001, 64002) clash with real catalog sections. The importer replaces them, and alice's two seeded plans get `needs_review = true`. **Person 1 to fix:** move the seed to real Spring 2027 sections.

## 2. Frontend

| Test | Result |
|---|---|
| Home page in guest mode | ✅ |
| Course search (public, no login) | ✅ |
| Guest is redirected to sign-in on protected pages | ✅ |
| Register a new account, then log in | ✅ |
| Register with an email that already exists | ✅ Rejected: "An account with that email already exists" |

## 3. STARS upload

Test PDFs were generated for a fictional film student ("Reel Trojan", ID 0000000000, BFA Film & Television Production) and for each error path.

| File | Expected | Result |
|---|---|---|
| Valid CS sample report (Testy Trojan) | Parsed | ✅ 9 courses, 4 requirements, 2 warnings |
| Valid film student report | Parsed | ✅ 11 courses, 4 requirements, 2 warnings |
| Scanned PDF (image only, no text layer) | "We couldn't read any text…" | ✅ |
| 45-page PDF | "That PDF has 45 pages…" | ✅ |
| Other invalid files (empty, renamed text/image, non-STARS PDF, header without courses, password-protected, truncated, over 10 MB) | Friendly error each | ✅ Uploaded, no 500s or blank page |

No stack traces appeared in the backend log during any upload.

## 4. Database verification

Run with `docs/testing/verify_db.sql` in MySQL Workbench.

| Check | Result |
|---|---|
| `users`: every password stored as `{bcrypt}$2a$…` | ✅ |
| No duplicate emails | ✅ 0 rows |
| One `academic_records` row per user; the re-upload replaced the old record | ✅ |
| `academic_records`: major = FILM AND TELEVISION PRODUCTION, minor = NULL, `stars_report` JSON stored | ✅ |
| `record_courses`: 11 rows (7 COMPLETED, 3 INPROGRESS, 1 TRANSFERRED); titles filled in from the catalog | ✅ |
| `requirements` / `requirement_options`: 1 GE + 4 MAJOR (CTPR 310; CTPR 327/335/340; CTCS 300/394/464; CTWR 414) | ✅ |
| Saved plan "test schedule 1": Spring 2027, 4 sections, all present in the catalog | ✅ |
| Integrity: no orphan `record_courses`/`plan_sections`, no plan sections missing from the catalog, no user with 2+ records | ✅ All 0 |
| Isolation: each user's plans and records are separate (alice 2/1, bob 0/0, test user 1/1) | ✅ |

### Notes

- `tags` has 19 rows (14 from the catalog + 5 left over from the old dev-seed fixture).
- The GE requirement has no options. The test report used the old-style `CATEGORY GE-A`, but catalog tags are `GE-20`…`GE-37`. If real STARS reports use the GE-A style, we may need a mapping.

## 5. Still to test

- [ ] Preferences: set unit limits, preferred hours, Friday off, Tuesday 12:00–13:00 unavailable; confirm they persist after refresh and in the `preference_*` tables
- [ ] Generate a Spring 2027 schedule with those preferences (no Friday classes, nothing in blocked times) and save it
- [ ] Edit a saved plan
- [ ] Delete a plan; confirm `plan_sections` cascade (integrity check stays at 0)
- [ ] Course eligibility (e.g. CTWR 414 is allowed after CTWR 413)
- [ ] Logout
- [ ] Fix the dev seed so it uses real catalog sections
