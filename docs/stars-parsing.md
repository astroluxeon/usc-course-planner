# STARS report upload and parsing

A student uploads the PDF of their STARS report and gets back a structured record: their program, their unit totals, every course they've taken or are taking, and what each requirement still needs. The planner uses that record to build one published semester's schedule.

## Where things live

| What | Where |
|---|---|
| Text extraction | `backend/.../parser/StarsPdfTextExtractor.java` |
| Parser | `backend/.../parser/STARSReportParser.java` |
| Result shape | `backend/.../parser/StarsReport.java` |
| Title lookup | `backend/.../parser/CourseTitleResolver.java`, `service/CatalogCourseTitleResolver.java` |
| Service | `backend/.../service/StarsReportService.java` |
| Endpoint | `backend/.../controller/AcademicRecordController.java` |
| Tests + fixture | `backend/src/test/.../parser/`, `backend/src/test/resources/stars/sample-report.txt` |
| Upload UI | `frontend/src/components/academic-record/StarsReportUpload.tsx` |
| API client | `frontend/src/services/academicRecordApi.ts`, `apiClient.ts` |
| Types | `frontend/src/types/AcademicRecord.ts` |

## The endpoint

```
POST /api/academic-record/stars     multipart/form-data, one part named "file"
200 -> StarsReport as JSON
400 -> {"error": "..."}   written for a student to read, not a stack trace
```

Successful uploads save the parsed report and replace the signed-in user's
`AcademicRecord`, `RecordCourse` rows, and unmet `Requirement` rows in one transaction.
The owner comes from the session, never from a submitted user ID. Rejected uploads
and failed database writes preserve the previous record. A per-account database lock
serializes concurrent uploads, including the first upload.

```
GET /api/academic-record/stars
200 -> the signed-in user's saved StarsReport
204 -> no saved report (including legacy records created without a STARS snapshot)
401 -> not signed in
```

The upload page reloads the saved report on return. Choosing another report keeps
the saved version until a replacement upload succeeds. No raw PDF is stored.

## Mapping into the academic record

- The full parsed JSON retains student/program metadata, unit totals, grades, all
  attempts, original requirement wording, and warnings. It never includes the USC ID.
- The planner projection has one effective row per canonical course code. Exact
  suffix matches take priority; a department/number fallback is accepted only when
  the catalog has one match. Transfer and historical codes absent from the catalog
  remain valid record entries. Ambiguous codes are retained without guessing a suffix.
- Earned USC credit takes priority over transfer credit, then in-progress work;
  the latest term wins within that status. Failed/withdrawn/non-credit grades
  (`F`, `W`, `WF`, `UW`, `NP`, `NC`, `U`, `AU`) and credit-deleted (`>D`) attempts
  stay in the saved report but cannot satisfy the planner's prerequisites.
- Explicit remaining course counts and unit minima are stored separately. The
  planner chooses enough distinct courses to meet the unit minimum using catalog
  units, rather than assuming every course is four units. Fractional earned course
  units are preserved as decimals.
- GE category choices link to existing catalog tags. Simple same-department
  ranges such as `MATH400 TO MATH499` expand against the current catalog. Explicit
  choice lists use canonical catalog codes where possible.
- Only numbered unmet subrequirements with `NEEDS` become planner obligations.
  Degree-wide unit/GPA totals remain in the full saved report. Unrecognized counts
  (for example, sub-groups) or unsupported choices remain unresolved obligations
  with an upload warning and no guessed options; the planner reports them as
  unsatisfiable. They are never silently considered complete. Long planner labels
  are shortened with a warning while the snapshot keeps their original text.

Flyway `V5__persist_stars_reports` adds the saved report, decimal course units, and
requirement unit minima. It uses a Java migration because MySQL and H2 have different
column-type alteration syntax; existing records and integer unit values are retained.

## What a STARS report looks like

Students save the report with the browser's **Print Report** button, so the upload is a print-to-PDF of the STARS web page. It has a real text layer, which is why PDFBox is enough and no OCR is involved. A scan or a screenshot has no text layer and is rejected with a message saying so.

The report is a series of blocks separated by lines of underscores. A block has a status and a title, then unit or GPA totals, then numbered sub-requirements, each of which can list courses and the codes you may pick from if it isn't satisfied yet.

A course row looks like this:

```
20253 CSCI103    L        4.0 B     Object Oriented Programming
20263 CSCI201             4.0 RG >IPPrinciples of Software Develo
+     20253 MATH225       4.0 C+    Linear Algebra and Linear Dif
```

That is: term code, course code, suffix letters, units, grade, an optional course flag, and the title.

### Things that make it awkward

- **The `>IP` flag runs into the title** with no space, so it has to be split off rather than left glued to the front of the name.
- **The gap between department and number is inconsistent** (`CSCI103`, `EE 109`, `EE   364`) because the department is its own fixed-width column. Codes are normalized to `DEPT NUM`.
- **Suffix letters are a separate column.** `L` means the course has a lab, and the catalog spells that course `CSCI 103L`, so the suffix is folded back into the code. `G`, `W`, `M`, `P` are GE markers; the catalog may append them in lower case (`PSYC 100Lg`), so `StarsReport.Course.lookupCandidates()` offers several spellings, most specific first.
- **Term codes are five digits**: four for the year, then `1` Spring, `2` Summer, `3` Fall. `20253` is Fall 2025.
- **The same course appears under several requirements.** Rows are collapsed on code plus term.
- **`99993 TRNSFR WORK` is a total, not a course.** It becomes `units.transferred`.
- **The legend at the end contains example rows** that look exactly like course rows. Parsing stops at the legend.

## Titles are truncated at the source

This is the one thing worth knowing before changing any of this.

**STARS cuts the title column at 29 characters.** `Discrete Methods in Computer Science` is printed as `Discrete Methods in Computer`, and `Principles of Software Development` as `Principles of Software Develo`. The missing characters are not in the PDF at all, so no change to the PDF library or the extraction settings will bring them back.

The course code survives intact, so the fix is to look the code up in the course catalog, which is loaded from classes.usc.edu data by `CourseDataService`. Each course carries a `titleSource` saying what you're looking at:

| `titleSource` | Meaning |
|---|---|
| `CATALOG` | Full title, looked up by code. Trust this one. |
| `STARS` | Short enough that STARS printed it whole. |
| `STARS_TRUNCATED` | Reached the column width and the catalog doesn't have the course, so it may be missing the end. The UI marks it "(shortened)". |

**So the catalog is what makes titles complete.** A course missing from `backend/src/main/resources/catalog/` will show a shortened title whenever its real name is 30 characters or longer. Adding courses to the catalog fixes those with no change to the parser.

One edge: a title cut at the width whose 30th character was a space comes through at 28 characters, which is indistinguishable from a genuinely 28-character title. Those are left unflagged rather than marking every title of that length as suspect.

### USC truncates too

The catalog can only be as complete as USC's own data, and **some of USC's course records are stored cut at 60 characters**. Their API returns `EE 364` as `Probability and Statistics for Engineers and Computer Scient`. It is not a universal limit: the Spring 2027 data has 45 titles longer than 60, up to 83, and many 60-character titles are complete. But there is a clear spike at exactly 60, and nothing downstream can recover an end cut at source, so a catalog title of exactly 60 characters gets `CATALOG_TRUNCATED` rather than `CATALOG` and the UI marks it shortened. That is a "possibly", shown because the title still beats the STARS text.

Course titles also change between years. `PHYS 151` was "Fundamentals of Physics I: Mechanics and Thermodynamics" in Fall 2025 and "Fundamentals of Physics I: Mechanics, Oscillations and Waves" in Spring 2027. A `Course` row stores one title, so a student's older coursework shows the course's current name. Fixing that properly would need a term dimension on `Course`.

## Building the catalog

`backend/tools/build-catalog.mjs` generates a term's catalog file from USC's Schedule of Classes API, which is what makes title completion work for real reports rather than the handful of courses in the sample file.

```
node backend/tools/build-catalog.mjs 20271
node backend/tools/build-catalog.mjs 20263 --no-sections -o /tmp/fall.json
```

It walks every school and program for the term, writes courses, units, departments, GE tags, prerequisites and sections to `catalog-<term>-<year>.json`, and prints a summary. `catalog.json` itself is the small fixture the catalog tests assert against, so the script never writes it; `catalog.files` in `application.yaml` points the app at the generated file. The script leaves out what the importer would reject rather than failing the whole file: courses outside 1 to 8 units, meetings with a `TBA` time, and instructor lists past the column width are trimmed or skipped and counted in the summary. `GeneratedCatalogImportTest` imports the generated file for real, so a regenerated catalog that no longer loads fails a test instead of the application. Prerequisites come back from USC without their suffix (`CSCI 103` for `CSCI 103L`), so the script repoints them at the real course codes; without that, almost every course would import as an unknown-prerequisite warning. Only terms USC currently publishes will work, which is usually the next two or three.

## Validation

The upload is rejected outright, with a message for the student, when the file is empty, isn't a PDF, is password protected, is damaged, has no text layer, has far too many pages, or has none of the markers a STARS report has.

Everything milder is a **warning** on `report.warnings` and the record is still returned, because a report that parses oddly is usually still mostly right and worth showing. Warnings cover titles that couldn't be completed, a missing name or program, course rows that don't add up against the report's own totals, and a report with no in-progress courses.

## Changing the parser

`STARSReportParser` is a pure function of the text: no Spring, no database. Tests run against `src/test/resources/stars/sample-report.txt`, which mirrors a real report's layout with invented student data and deliberately includes every awkward case listed above. Add a case to the fixture before fixing a parsing bug.

Real STARS reports contain a student's name, USC ID and full academic history, so don't commit one. The parser never reads the ID number, deliberately: the planner doesn't need it, and not reading it means it can't reach the logs, the response or the database.
