# End-to-End Test Report

**Tester:** Zoe (Person 1 – Database)
**Test dates:** 2026-12-03 and 2026-12-04
**Build:** `master`, run locally with the `dev` profile (re-pulled on 12-04 after the frontend update)
**Environment:** Windows, JDK 21, Node 24, MySQL 8 (local), frontend on `localhost:5173`, backend on `localhost:8080`

## Summary

| Area | Status |
|---|---|
| Automated test suite (`mvnw clean test`, MySQL tests enabled) | ✅ 345 tests, 0 failures |
| Backend startup, Flyway migrations, catalog import | ✅ |
| Frontend (guest mode, search, auth, STARS upload) | ✅ |
| STARS upload – valid and invalid files | ✅ |
| Preferences (save, persist, stored in DB) | ✅ |
| Generate / save / edit / delete schedules | ✅ |
| Schedule validation (prerequisites, preferred hours, unit minimum) | ✅ |
| Database verification (SQL checks in MySQL Workbench) | ✅ |
| Logout and guest mode | ✅ |

## 1. Backend startup

- Flyway applied V1–V5 and the repeatable dev seed; every `success = 1`.
- Catalog import (`catalog-spring-2027.json`): 4241 courses, 8223 sections, 9706 meeting times.
- Known issue: the dev seed's section IDs (29901, 29905, 29910, 29911, 29930, 29940, 64001, 64002) clash with real catalog sections. The importer replaces them, and alice's two seeded plans get `needs_review = true`. **Person 1 to fix:** move the seed to real Spring 2027 sections.

## 2. Frontend

| Test | Result |
|---|---|
| Home page in guest mode | ✅ |
| Course search (public, no login) | ✅ |
| Guest is redirected to sign-in on protected pages (12-03 build) | ✅ |
| Sign out (12-04 build): header switches to "Guest mode", none of the account's data is shown | ✅ |
| Guest can open Preferences and save; message says "Saved for this tab. Log in to keep your preferences." (kept only in this tab) | ✅ By design in the updated frontend |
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

## 4. Preferences and schedules (12-04)

Preferences used: 12–18 units, preferred hours 9:00 AM–5:00 PM, Friday off, Tuesday 12:00–1:00 PM unavailable.

| Test | Result |
|---|---|
| Save preferences; values still there after refresh | ✅ |
| Generate a Spring 2027 schedule → **film test** (CTWR 414, CTCS 300 lecture + discussion, CTPR 327) | ✅ No Friday classes, nothing in Tue 12–1 PM, "No conflicts" |
| Save the generated schedule | ✅ Appears under Saved schedules |
| Edit with "Change sections" → **film test 2** (CTCS 300 discussion moved from Wed 1 PM to Wed 12 PM) | ✅ Change saved and stored in DB |
| Build manually: CTWR 414 + CTPR 421 → **New schedule** | ✅ Flagged as "Schedule has conflicts" |
| Prerequisite check: CTPR 421 | ✅ "Conflict: CTPR 421 requires CTPR 310, CTPR 335" |
| Prerequisite check: CTWR 414 (CTWR 413 already completed) | ✅ Allowed, no conflict |
| Class outside preferred hours | ✅ Warning shown (e.g. "CTPR 327 meets 6:30 PM–9:30 PM, outside your preferred hours") |
| Unit total below minimum | ✅ Warning shown ("This term has 9 units, below your minimum of 12") |
| Delete "test schedule 1" | ✅ Removed from the list and from the DB |

**Observation:** the generator honors Friday off and the unavailable block as hard rules, and treats preferred hours and the unit minimum as soft rules (it warns instead of blocking). For this film student it only reached 9 units, probably because few eligible Spring 2027 courses fit around Friday off. Worth a quick look by whoever owns the generator to confirm this is expected.

## 5. Database verification

Checked with SQL queries in MySQL Workbench.

| Check | Result |
|---|---|
| `users`: every password stored as `{bcrypt}$2a$…` | ✅ |
| No duplicate emails | ✅ 0 rows |
| One `academic_records` row per user; a re-upload replaces the old record | ✅ |
| `academic_records`: major = FILM AND TELEVISION PRODUCTION, minor = NULL, `stars_report` JSON stored | ✅ |
| `record_courses`: 11 rows (7 COMPLETED, 3 INPROGRESS, 1 TRANSFERRED); titles filled in from the catalog | ✅ |
| `requirements` / `requirement_options`: 1 GE + 4 MAJOR (CTPR 310; CTPR 327/335/340; CTCS 300/394/464; CTWR 414) | ✅ |
| `preferences`: min 12.0, max 18.0, 09:00–17:00 | ✅ |
| `preference_days_off`: FRIDAY | ✅ |
| `preference_unavailable_times`: TUESDAY 12:00–13:00 | ✅ |
| `plans`: New schedule, film test, film test 2 (all Spring 2027); deleted plan is gone | ✅ |
| `plan_sections` + `meeting_times`: no FRIDAY rows, no Tuesday class in 12:00–13:00 for generated plans | ✅ |
| Integrity: no orphan `record_courses`/`plan_sections` (delete cascades correctly), no plan sections missing from the catalog, no user with 2+ records | ✅ All 0 |
| Isolation: each user's plans and records are separate | ✅ |

### Notes

- `tags` has 19 rows (14 from the catalog + 5 left over from the old dev-seed fixture).
- The GE requirement has no options. The test report used the old-style `CATEGORY GE-A`, but catalog tags are `GE-20`…`GE-37`. If real STARS reports use the GE-A style, we may need a mapping.
- Timestamps are stored in different time zones: `preferences.updated_at` looks like UTC (e.g. 02:32 next day), while `plans.updated_at` and `academic_records.updated_at` look like local Pacific time. Not user-facing, but worth making consistent.

## 6. Still to do

- [x] Logout: signed out; account data hidden; guest preferences are tab-only
- [ ] Fix the dev seed so it uses real catalog sections (Person 1)
- [ ] (Optional) Confirm with the generator owner that 9 units / soft unit minimum is expected
