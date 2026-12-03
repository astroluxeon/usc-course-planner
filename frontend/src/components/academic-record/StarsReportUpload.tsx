import { useCallback, useEffect, useRef, useState } from 'react'
import type { DragEvent } from 'react'
import type {
  StarsCourse,
  StarsReport,
  StarsRequirement,
  StarsUnits,
} from '../../types/AcademicRecord'
import { titleMayBeTruncated } from '../../types/AcademicRecord'
import type { CourseStatus, Term } from '../../types/enums'
import {
  MAX_UPLOAD_BYTES,
  getSavedStarsReport,
  uploadStarsReport,
  validateStarsFile,
  type StarsUpload,
} from '../../services/academicRecordApi'

/**
 * Provides the STARS PDF upload interface.
 *
 * Four things happen in here, in order: pick a file (click or drag), send it with a
 * progress bar, wait while the backend reads it, then show what came back.
 *
 * The progress bar covers the upload only. Once the bytes are up, the server still
 * has to pull the text out of the PDF and parse it, which the bar can't measure, so
 * the UI switches to an indeterminate "reading" state rather than sitting at 100%.
 */

type Stage = 'loading' | 'idle' | 'uploading' | 'parsing' | 'done' | 'error'

const TERM_ORDER: Record<Term, number> = { SPRING: 1, SUMMER: 2, FALL: 3 }

const STATUS_LABELS: Record<CourseStatus, string> = {
  COMPLETED: 'Completed',
  INPROGRESS: 'In progress',
  TRANSFERRED: 'Transfer',
}

const STATUS_CLASS: Record<CourseStatus, string> = {
  COMPLETED: 'pill pill-done',
  INPROGRESS: 'pill pill-active',
  TRANSFERRED: 'pill pill-transfer',
}

function titleCase(word: string): string {
  return word.charAt(0) + word.slice(1).toLowerCase()
}

function termLabel(course: StarsCourse): string {
  return `${titleCase(course.term)} ${course.year}`
}

interface TermGroup {
  key: string
  label: string
  courses: StarsCourse[]
  units: number
}

/** Groups courses by the term they were taken in, oldest first. */
function groupByTerm(courses: StarsCourse[]): TermGroup[] {
  const groups = new Map<string, TermGroup>()
  for (const course of courses) {
    const key = `${course.year}-${TERM_ORDER[course.term]}`
    let group = groups.get(key)
    if (!group) {
      group = { key, label: termLabel(course), courses: [], units: 0 }
      groups.set(key, group)
    }
    group.courses.push(course)
    group.units += course.units
  }
  return [...groups.values()].sort((a, b) => a.key.localeCompare(b.key, 'en', { numeric: true }))
}

/** Requirements with anything still outstanding, which is what a planner needs. */
function outstanding(requirements: StarsRequirement[]): StarsRequirement[] {
  return requirements.filter(
    (requirement) =>
      requirement.status !== 'OK' &&
      requirement.subRequirements.some((sub) => sub.needs !== null),
  )
}

function formatUnits(value: number | null): string {
  return value === null ? '—' : value.toFixed(1).replace(/\.0$/, '')
}

export default function StarsReportUpload({ onSaved }: { onSaved: () => void }) {
  const [stage, setStage] = useState<Stage>('loading')
  const [percent, setPercent] = useState(0)
  const [savedFileName, setSavedFileName] = useState<string | null>(null)
  const [fileName, setFileName] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [report, setReport] = useState<StarsReport | null>(null)
  const [dragging, setDragging] = useState(false)

  const inputRef = useRef<HTMLInputElement>(null)
  const uploadRef = useRef<StarsUpload | null>(null)

  useEffect(() => {
    const controller = new AbortController()
    void getSavedStarsReport(controller.signal)
      .then((saved) => {
        if (controller.signal.aborted) return
        setReport(saved)
        setStage(saved === null ? 'idle' : 'done')
      })
      .catch((cause: unknown) => {
        if (controller.signal.aborted) return
        setError(cause instanceof Error ? cause.message : 'Could not load your saved report.')
        setStage('error')
      })
    return () => {
      controller.abort()
      const upload = uploadRef.current
      uploadRef.current = null
      upload?.abort()
    }
  }, [])

  const start = useCallback((file: File) => {
    if (uploadRef.current) return
    const problem = validateStarsFile(file)
    setFileName(file.name)
    if (problem) {
      setStage('error')
      setError(problem)
      return
    }

    setStage('uploading')
    setPercent(0)
    setError(null)

    const upload = uploadStarsReport(file, (next) => {
      setPercent(next)
      if (next >= 100) setStage('parsing')
    })
    uploadRef.current = upload

    upload.result
      .then((parsed) => {
        if (uploadRef.current !== upload) return
        setReport(parsed)
        setSavedFileName(file.name)
        setStage('done')
        onSaved()
      })
      .catch((cause: unknown) => {
        if (uploadRef.current !== upload) return
        setError(cause instanceof Error ? cause.message : 'The upload failed.')
        setStage('error')
      })
      .finally(() => {
        if (uploadRef.current === upload) uploadRef.current = null
      })
  }, [onSaved])

  const onDrop = useCallback(
    (event: DragEvent<HTMLDivElement>) => {
      event.preventDefault()
      setDragging(false)
      const file = event.dataTransfer.files[0]
      if (file) start(file)
    },
    [start],
  )

  const reset = useCallback(() => {
    const upload = uploadRef.current
    uploadRef.current = null
    upload?.abort()
    setStage('idle')
    setPercent(0)
    setFileName(null)
    setError(null)
    if (inputRef.current) inputRef.current.value = ''
  }, [])

  function showSaved() {
    reset()
    setStage('done')
  }

  const busy = stage === 'uploading' || stage === 'parsing'

  return (
    <section className="stars-upload" aria-labelledby="stars-upload-heading">
      <h2 id="stars-upload-heading">Upload your STARS report</h2>

      {stage === 'loading' && <p role="status">Loading your saved report...</p>}

      {stage !== 'done' && stage !== 'loading' && (
        <>
          <p className="stars-hint">
            Open your report at stars.usc.edu, choose <strong>Print Report</strong>, and save it as
            a PDF. Up to {MAX_UPLOAD_BYTES / (1024 * 1024)} MB. A successful upload replaces your
            saved academic record; your current record is kept if the upload fails.
          </p>

          <div
            className={`stars-dropzone${dragging ? ' is-dragging' : ''}${busy ? ' is-busy' : ''}`}
            onDragOver={(event) => {
              event.preventDefault()
              if (!busy) setDragging(true)
            }}
            onDragLeave={() => setDragging(false)}
            onDrop={onDrop}
          >
            <label className="stars-filelabel" htmlFor="stars-file">
              {dragging ? 'Drop it here' : 'Drag your STARS PDF here, or choose a file'}
            </label>
            <input
              ref={inputRef}
              id="stars-file"
              type="file"
              accept="application/pdf,.pdf"
              disabled={busy}
              onChange={(event) => {
                const file = event.target.files?.[0]
                if (file) start(file)
              }}
            />
          </div>
        </>
      )}

      <div aria-live="polite" className="stars-status">
        {busy && (
          <div className="stars-progress">
            <p>
              {stage === 'uploading'
                ? `Uploading ${fileName ?? 'your report'}… ${percent}%`
                : `Reading ${fileName ?? 'your report'}…`}
            </p>
            <div
              className={`bar${stage === 'parsing' ? ' bar-indeterminate' : ''}`}
              role="progressbar"
              aria-label={stage === 'uploading' ? 'Upload progress' : 'Reading report'}
              aria-valuenow={stage === 'uploading' ? percent : undefined}
              aria-valuemin={0}
              aria-valuemax={100}
            >
              <div className="bar-fill" style={{ width: stage === 'parsing' ? '100%' : `${percent}%` }} />
            </div>
            <button type="button" onClick={report ? showSaved : reset}>
              Cancel
            </button>
          </div>
        )}

        {report && !busy && stage !== 'done' && (
          <button className="text-button" type="button" onClick={showSaved}>View saved report</button>
        )}

        {stage === 'error' && error !== null && (
          <div className="stars-error" role="alert">
            <p>
              <strong>That didn{'’'}t work.</strong> {error}
            </p>
            <button type="button" onClick={reset}>
              Try another file
            </button>
          </div>
        )}
      </div>

      {stage === 'done' && report !== null && (
        <ReportResults report={report} fileName={savedFileName} onReset={reset} />
      )}
    </section>
  )
}

function ReportResults({
  report,
  fileName,
  onReset,
}: {
  report: StarsReport
  fileName: string | null
  onReset: () => void
}) {
  const { student, units, courses, warnings } = report
  const groups = groupByTerm(courses)
  const remaining = outstanding(report.requirements)

  return (
    <div className="stars-results">
      <p role="status">Saved to your academic record. You can return to this page to view it again.</p>
      <div className="stars-results-head">
        <h3>What we read from your report</h3>
        <button type="button" onClick={onReset}>
          Upload a different report
        </button>
      </div>

      <p className="stars-hint">
        {fileName !== null ? `${fileName} — ` : ''}
        {courses.length} course{courses.length === 1 ? '' : 's'} across {groups.length} term
        {groups.length === 1 ? '' : 's'}
        {student.preparedOn !== null ? `, prepared ${student.preparedOn}` : ''}.
      </p>

      <dl className="stars-summary">
        {student.name !== null && (
          <div>
            <dt>Student</dt>
            <dd>{student.name}</dd>
          </div>
        )}
        {student.major !== null && (
          <div>
            <dt>Major</dt>
            <dd>{titleCase(student.major)}</dd>
          </div>
        )}
        {student.minor !== null && (
          <div>
            <dt>Minor</dt>
            <dd>{student.minor}</dd>
          </div>
        )}
        {student.classLevel !== null && (
          <div>
            <dt>Class level</dt>
            <dd>{student.classLevel}</dd>
          </div>
        )}
        {student.catalogYear !== null && (
          <div>
            <dt>Catalog year</dt>
            <dd>{student.catalogYear}</dd>
          </div>
        )}
      </dl>

      <UnitProgress units={units} />

      {warnings.length > 0 && (
        <div className="stars-warnings">
          <h4>Worth knowing</h4>
          <ul>
            {warnings.map((warning) => (
              <li key={warning}>{warning}</li>
            ))}
          </ul>
        </div>
      )}

      <h4>Courses</h4>
      {groups.map((group) => (
        <div className="stars-table-scroll" key={group.key}>
          <table className="stars-courses">
            <caption>
              {group.label} <span className="stars-caption-units">{formatUnits(group.units)} units</span>
            </caption>
            <thead>
              <tr>
                <th scope="col">Course</th>
                <th scope="col">Title</th>
                <th scope="col">Units</th>
                <th scope="col">Grade</th>
                <th scope="col">Status</th>
              </tr>
            </thead>
            <tbody>
              {group.courses.map((course, index) => (
                <tr key={`${course.code}-${index}`}>
                  <td>{course.code}</td>
                  <td>
                    {course.title}
                    {titleMayBeTruncated(course) && (
                      <>
                        {' '}
                        <abbr
                          className="stars-truncated"
                          title={
                            course.titleSource === 'CATALOG_TRUNCATED'
                              ? "This title is exactly 60 characters in USC's course data, the length at which some of their records are cut off, so the end may be missing at the source."
                              : "STARS shortens long titles to fit its column. This course isn't in the catalog yet, so we couldn't look up the full name."
                          }
                        >
                          (shortened)
                        </abbr>
                      </>
                    )}
                  </td>
                  <td>{formatUnits(course.units)}</td>
                  <td>{course.grade}</td>
                  <td>
                    <span className={STATUS_CLASS[course.status]}>{STATUS_LABELS[course.status]}</span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ))}

      {remaining.length > 0 && (
        <>
          <h4>Still outstanding</h4>
          <ul className="stars-requirements">
            {remaining.map((requirement) => (
              <li key={requirement.title}>
                <p className="stars-req-title">{titleCase(requirement.title)}</p>
                <ul>
                  {requirement.subRequirements
                    .filter((sub) => sub.needs !== null)
                    .map((sub) => (
                      <li key={sub.number}>
                        <span className="stars-req-needs">{sub.needs}</span>{' '}
                        {titleCase(sub.title)}
                        {sub.selectFrom.length > 0 ? (
                          <span className="stars-req-choices"> from {sub.selectFrom.join(', ')}</span>
                        ) : sub.selectFromRaw !== null ? (
                          <span className="stars-req-choices"> from {sub.selectFromRaw}</span>
                        ) : null}
                      </li>
                    ))}
                </ul>
              </li>
            ))}
          </ul>
        </>
      )}
    </div>
  )
}

function UnitProgress({ units }: { units: StarsUnits }) {
  const required = units.required
  const earned = units.earned ?? 0
  const inProgress = units.inProgress ?? 0
  const earnedPercent = required !== null && required > 0 ? Math.min(100, (earned / required) * 100) : 0
  const inProgressPercent =
    required !== null && required > 0 ? Math.min(100 - earnedPercent, (inProgress / required) * 100) : 0

  return (
    <div className="stars-units">
      <h4>Units toward the degree</h4>
      {required !== null && (
        <div className="bar bar-stacked" role="img" aria-label={`${formatUnits(earned)} units earned and ${formatUnits(inProgress)} in progress of ${formatUnits(required)} required`}>
          <div className="bar-fill" style={{ width: `${earnedPercent}%` }} />
          <div className="bar-fill bar-fill-pending" style={{ width: `${inProgressPercent}%` }} />
        </div>
      )}
      <dl className="stars-summary">
        <div>
          <dt>Earned</dt>
          <dd>{formatUnits(units.earned)}</dd>
        </div>
        <div>
          <dt>In progress</dt>
          <dd>{formatUnits(units.inProgress)}</dd>
        </div>
        <div>
          <dt>Still needed</dt>
          <dd>{formatUnits(units.needed)}</dd>
        </div>
        <div>
          <dt>Required</dt>
          <dd>{formatUnits(units.required)}</dd>
        </div>
        {units.transferred !== null && (
          <div>
            <dt>Transferred</dt>
            <dd>{formatUnits(units.transferred)}</dd>
          </div>
        )}
        {units.cumulativeGpa !== null && (
          <div>
            <dt>USC GPA</dt>
            <dd>{units.cumulativeGpa.toFixed(3)}</dd>
          </div>
        )}
      </dl>
    </div>
  )
}
