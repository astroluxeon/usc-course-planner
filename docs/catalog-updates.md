# Course catalog data

The catalog is the course data the planner works from: **courses, sections, meeting times, tags and prerequisites**. It's loaded into the database from JSON files. One file holds one term.

## Where things live (all under `backend/src/main/java/com/astroluxeon/usccourseplanner/`)

| What | Where |
|---|---|
| Entities | `model/Course.java`, `Section.java`, `MeetingTime.java`, `Tag.java` |
| Repositories | `repository/CourseRepository.java`, `SectionRepository.java`, `TagRepository.java` |
| Loader | `service/CourseDataService.java` |
| Loader helpers | `service/catalog/` (file format, result, startup loader) |
| Catalog files | `backend/src/main/resources/catalog/*.json` |
| Tests | `backend/src/test/.../service/CourseDataServiceTest.java` |

## Data model

```
Course   id = code ("CSCI 201"); title, units, department, description
 ├── tags           many-to-many → Tag ("CS-CORE", "GE-A", ...)
 ├── prerequisites  many-to-many → Course
 └── sections       one-to-many  → Section   id = USC section number (29930)
                                   term (Term enum), year, type (SectionType enum), instructor, capacity
                                     └── meetingTimes one-to-many → MeetingTime (day, start, end, location)
```

Tables: `courses`, `tags`, `course_tags`, `course_prerequisites`, `sections`, `meeting_times`.

- **A course's code is its ID.** Use `courseRepository.findById("CSCI 201")`. Codes are cleaned up to `DEPT NUM` with one space, uppercase (`csci-201` → `CSCI 201`). Lab courses keep the letter (`CSCI 103L`).
- **A section's ID is its USC section number.** Use `sectionRepository.findById(29930)`.
- **A section belongs to a course; it doesn't extend Course.** The skeleton had `Section extends Course`, but then every section would copy the course's title, units and prereqs, and `courseRepository.findAll()` would return sections too. Use `section.getCourse()` to get the course's info.
- **One MeetingTime row per day.** A Mon/Wed lecture is two rows. `meetingA.overlaps(meetingB)` checks for a conflict, and `sectionA.conflictsWith(sectionB)` checks all their meetings. Back-to-back classes don't count as conflicts.
- **Tags link courses to requirements.** `courseRepository.findByTags_Name("CS-CORE")` returns every course with that tag.
- **Sections for one term:** `sectionRepository.findByCourse_CodeAndTermAndYear("CSCI 201", Term.SPRING, 2027)`.

## Turning on catalog loading

Loading is on by default in `application.yaml` (turn it off with `CATALOG_LOAD_ON_STARTUP=false`):

```yaml
catalog:
  load-on-startup: true
  # comma-separated, one file per term, loaded in order
  files: classpath:catalog/catalog.json
```

The tables themselves are created by the Flyway migration, not by Hibernate
(`ddl-auto=validate`). See [database.md](database.md).

On startup the app imports each listed file and logs a summary, for example `4 courses created, 3 updated, 12 sections upserted, 1 removed`. Any warnings get logged as well. You can leave loading on, because re-importing an unchanged file doesn't change anything.

## How to update the catalog

1. Edit the term's JSON file, or copy it to `catalog-fall-2027.json` for a new term and add that to `catalog.files`.
2. Restart the backend.
3. Check the startup log for the summary and any warnings.
4. Run the tests before pushing: `cd backend && ./mvnw test`.

### File format

```json
{
  "term": "SPRING",
  "year": 2027,
  "tags": [{ "name": "CS-CORE", "description": "Required lower-division CS core" }],
  "courses": [
    {
      "code": "CSCI 201",
      "title": "Principles of Software Development",
      "units": 4,
      "department": "CSCI",
      "description": "optional",
      "tags": ["CS-CORE"],
      "prerequisites": ["CSCI 104L"],
      "sections": [
        {
          "id": 29930,
          "type": "LECTURE",
          "instructor": "TBA",
          "capacity": 120,
          "meetings": [
            { "days": ["TUE", "THU"], "start": "14:00", "end": "15:50", "location": "SGM 101" }
          ]
        }
      ]
    }
  ]
}
```

- `term`: `FALL`, `SPRING` or `SUMMER` (the `Term` enum).
- `type`: `LECTURE`, `DISCUSSION`, `LAB` or `QUIZ` (the `SectionType` enum). `LEC`, `DIS` and `QZ` also work.
- `days`: `MON` through `SUN` or full names. `TH` and `R` also mean Thursday.
- `start` / `end`: 24-hour `HH:mm`.
- `department`: optional. If it's missing, it's taken from the code.
- `completeTerm`: optional, defaults to false. Set true only for a complete term snapshot;
  sections missing from that snapshot are cancelled even if their course is omitted.
  The catalog generator sets it when sections are included, and leaves it false for `--no-sections`.
- For a partial update, omit `sections` to update course metadata without changing offerings.
  An explicit `sections: []` cancels all offerings of that course for the imported term.
- A tag used on a course gets created automatically if it isn't in the top-level `tags` list.

### What an import does

| Situation | Result |
|---|---|
| Course in file, not in DB | Created |
| Course in file and DB | Fields, tags and prereqs replaced with what the file says |
| Course in DB, not in file | Course row is kept. Its offerings are kept unless `completeTerm` is true |
| Section in file | Created or updated, matched on section number |
| Section number now belongs to another course or term | Previous offering is retired before that number is reused |
| Section in DB for this term, missing from an explicit section list or complete snapshot | Deleted, including its old meetings |
| Renumbered section | Old number is retired and the new number is inserted; no identity match is guessed |
| Meeting times | Changed meetings are replaced; identical imports retain existing meeting rows |
| Saved plan referencing a retired offering | Obsolete selection removed, other selections and the plan retained, `needs_review` set true |
| Saved plan referencing an offering whose details changed | Selection retained, `needs_review` set true |
| Prereq that doesn't exist | Skipped with a warning; the import continues |
| Invalid data (bad term, bad code, end before start, duplicate incoming section number, units outside 1–8) | **The whole import fails and nothing is saved.** The error names the course and section |

## Calling it from code

```java
@Autowired CourseDataService courseDataService;

ImportResult result = courseDataService.importCatalog(inputStream); // or a CatalogFile object
result.warnings(); // anything that was skipped
```

Warnings also identify replaced section numbers and saved plans that need review.
All retirements, plan-link changes, replacement rows, and metadata updates share one
transaction. Incoming data is validated first, plan links are flushed before old
sections are removed, and removal is flushed before a primary key is reused. A
later failure rolls everything back. Database uniqueness and foreign keys remain enabled.

Flyway migration `V4__mark_plans_for_catalog_review.sql` adds `plans.needs_review`;
older migration checksums are unchanged. The flag is available on `Plan.isNeedsReview()`
for the saved-plan UI to surface when that UI is connected. The importer never guesses
which newly numbered or newly added section a student would want as a replacement.

If we later pull data from the USC Schedule of Classes API, convert the API response into a `CatalogFile` and call `importCatalog(file)`. The database logic doesn't change.

## Known limitations

- `catalog.json` holds **sample data**: real USC courses, but made-up section numbers, times and rooms.
- No automatic pull from the USC Schedule of Classes yet. Data is entered by hand into the JSON.
- Prerequisites are a flat "all required" list. "A or B" prereqs and corequisites aren't modeled yet.
- The schema stores one offering per section number. Reuse in a later term retires the
  previous offering and marks affected saved plans for review. Keeping all historical
  offerings under the same number would require a different section identity/schema.
