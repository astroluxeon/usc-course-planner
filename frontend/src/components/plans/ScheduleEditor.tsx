import { useEffect, useId, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { errorMessage } from '../../services/apiClient'
import { deletePlan, removePlanSection, savePlan } from '../../services/planApi'
import { checkPlan } from '../../services/planCheckApi'
import type { CourseDetail } from '../../types/Course'
import type { Term } from '../../types/enums'
import type { SavedPlan } from '../../types/Plan'
import type { PlanCheckResponse } from '../../types/PlanCheck'
import type { PlanViewCourse } from '../../types/PlanView'
import type { Preferences } from '../../types/Preferences'
import type { CatalogSection } from '../../types/Section'
import { planSectionIds, savedCourses, toPlanSection } from '../../utils/scheduleUtils'
import { termLabel } from '../../utils/termUtils'
import ErrorMessage from '../common/ErrorMessage'
import LoadingIndicator from '../common/LoadingIndicator'
import PlanCourseList from './PlanCourseList'
import PlanIssueList from './PlanIssueList'
import ScheduleCalendar from './ScheduleCalendar'
import SectionPicker, { ScheduleCourseSearch } from './SectionPicker'
import TermFields from './TermFields'
import type { PublishedTerm } from '../../hooks/usePublishedTerms'

interface EditorProps {
  initialTerm: Term
  initialYear: number
  initialCourses?: PlanViewCourse[]
  initialSaved?: SavedPlan
  initialCourseCode?: string
  generated?: boolean
  availableTerms: PublishedTerm[]
  preferences?: Preferences
  onSaved?: (plan: SavedPlan) => void
}

export default function ScheduleEditor({
  initialTerm, initialYear, initialCourses, initialSaved, initialCourseCode,
  generated = false, availableTerms, preferences, onSaved,
}: EditorProps) {
  const navigate = useNavigate()
  const editFormId = useId()
  const pickerAnchor = useRef<HTMLDivElement>(null)
  const [saved, setSaved] = useState(initialSaved)
  const [name, setName] = useState(initialSaved?.name ?? (generated ? `${termLabel({ term: initialTerm, year: initialYear })} schedule` : 'New schedule'))
  const [term, setTerm] = useState(initialTerm)
  const [year, setYear] = useState(String(initialYear))
  const [courses, setCourses] = useState(() => initialSaved ? savedCourses(initialSaved) : initialCourses ?? [])
  const [lastCheck, setLastCheck] = useState<{
    courses: PlanViewCourse[]
    term: Term
    year: number
    result?: PlanCheckResponse
    error?: string
  } | null>(() => initialSaved ? { courses, result: initialSaved.check, term: initialSaved.term, year: initialSaved.year } : null)
  const [selection, setSelection] = useState<{ code: string; replace?: string } | null>(
    () => initialCourseCode ? { code: initialCourseCode } : null,
  )
  const [action, setAction] = useState<'save' | 'remove' | 'delete' | null>(null)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')
  const [reviewed, setReviewed] = useState(false)
  const numericYear = Number(year)
  const validYear = availableTerms.some(item => item.year === numericYear && item.term === term)
  const checked = lastCheck?.courses === courses && lastCheck.term === term && lastCheck.year === numericYear ? lastCheck : null
  const sectionIds = planSectionIds(courses)
  const displayedCourses = courses.map((course, index) => {
    const resolved = checked?.result?.courses[index]
    if (!resolved) return course
    return {
      ...course,
      name: resolved.name ?? course.name,
      units: resolved.units,
      sections: course.sections.map(section => section.meetings !== undefined ? section
        : resolved.sections.find(item => item.sectionId === section.sectionId) ?? section),
    }
  })

  useEffect(() => {
    if (!validYear || checked) return
    const controller = new AbortController()
    checkPlan({
      term, year: numericYear,
      courses: courses.map(course => ({
        courseId: course.courseId,
        sections: course.sections.map(section => ({ sectionId: section.sectionId })),
      })),
    }, controller.signal)
      .then(result => { if (!controller.signal.aborted) setLastCheck({ courses, result, term, year: numericYear }) })
      .catch(failure => {
        if (!controller.signal.aborted) setLastCheck({ courses, error: errorMessage(failure), term, year: numericYear })
      })
    return () => controller.abort()
  }, [validYear, checked, courses, term, numericYear])

  function beginSelection(code: string, replace?: string) {
    setSelection({ code, replace })
    setError('')
    pickerAnchor.current?.scrollIntoView({ block: 'nearest' })
    pickerAnchor.current?.focus({ preventScroll: true })
  }

  function applySections(course: CourseDetail, sections: CatalogSection[]) {
    const replaced = selection?.replace ?? course.courseID
    setCourses(current => {
      const original = current.find(item => item.courseId === replaced)
      const alternatives = original?.alternativeCourseIds?.filter(code => code !== course.courseID) ?? []
      if (original && replaced !== course.courseID) alternatives.unshift(replaced)
      const entry: PlanViewCourse = {
        courseId: course.courseID,
        name: course.courseName,
        units: course.units,
        sections: sections.map(toPlanSection),
        requirementType: original?.requirementType ?? null,
        requirementName: original?.requirementName,
        alternativeCourseIds: alternatives,
      }
      return original
        ? current.map(item => item.courseId === replaced ? entry : item)
        : [...current, entry]
    })
    setSelection(null)
    setStatus('Section choices updated in this draft.')
  }

  function acceptSaved(plan: SavedPlan) {
    const current = savedCourses(plan)
    setSaved(plan)
    setCourses(current)
    setLastCheck({ courses: current, result: plan.check, term: plan.term, year: plan.year })
    onSaved?.(plan)
  }

  async function removeSection(courseId: string, sectionId: string) {
    if (action) return
    setError('')
    setStatus('')
    const unchanged = !generated && saved && term === saved.term && numericYear === saved.year
      && name.trim() === saved.name && !reviewed
      && sectionIds.length === saved.sections.length
      && saved.sections.every(section => sectionIds.includes(section.sectionId))
    if (unchanged) {
      if (!window.confirm(`Remove ${courseId} section ${sectionId} from this saved schedule?`)) return
      setAction('remove')
      try {
        acceptSaved(await removePlanSection(saved.id, Number(sectionId)))
        setSelection(null)
        setStatus('Section removed from the saved schedule.')
      } catch (failure) {
        setError(errorMessage(failure))
      } finally {
        setAction(null)
      }
      return
    }

    setCourses(current => current.flatMap(course => {
      if (course.courseId !== courseId) return [course]
      const sections = course.sections.filter(section => section.sectionId !== sectionId)
      return sections.length ? [{ ...course, sections }] : []
    }))
    setSelection(null)
  }

  async function handleSave(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (action || !name.trim() || !validYear) return
    setAction('save')
    setError('')
    setStatus('')
    try {
      const plan = await savePlan({ name: name.trim(), term, year: numericYear, sectionIds, reviewed }, saved?.id)
      if (generated) {
        setSaved(plan)
        setName(plan.name)
        setReviewed(false)
        setStatus('Schedule saved. You can continue editing your previews.')
      } else if (!saved) {
        navigate(`/plans/${plan.id}`, { state: { saved: true } })
      } else {
        acceptSaved(plan)
        setName(plan.name)
        setReviewed(false)
        setSelection(null)
        setStatus('Schedule saved.')
      }
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setAction(null)
    }
  }

  async function handleDelete() {
    if (!saved || action || !window.confirm(`Delete “${saved.name}”?`)) return
    setAction('delete')
    setError('')
    setStatus('')
    try {
      await deletePlan(saved.id)
      navigate('/', { replace: true })
    } catch (failure) {
      setError(errorMessage(failure))
      setAction(null)
    }
  }

  const issues = checked?.result?.issues ?? []
  const units = checked?.result?.totalUnits ?? courses.reduce((total, course) => total + (course.units ?? 0), 0)
  const selectedCount = displayedCourses.filter(course => course.sections.length > 0).length
  const busy = action !== null
  const canChangeTerm = !generated && sectionIds.length === 0
  const sectionEditor = selection && validYear
    ? <SectionPicker
        key={`${selection.code}:${selection.replace ?? ''}:${term}:${year}`}
        disabled={busy}
        code={selection.code}
        term={term}
        year={numericYear}
        selectedIds={courses.find(course => course.courseId === selection.code)?.sections.map(section => section.sectionId) ?? []}
        replacing={Boolean(selection.replace && selection.replace !== selection.code)}
        onApply={applySections}
        onCancel={() => setSelection(null)}
      />
    : null

  return (
    <div className="form-stack">
      <section className="panel form-stack">
        <form id={editFormId} className="form-stack" onSubmit={handleSave}>
          <fieldset disabled={busy} className="form-stack">
            <label>Schedule name<input required maxLength={64} value={name} onChange={event => setName(event.target.value)} /></label>
            {canChangeTerm ? (
              <div className="planner-fields"><TermFields term={term} year={year}
                onChange={value => { setTerm(value.term); setYear(String(value.year)) }} options={availableTerms} /></div>
            ) : (
              <p className="muted">
                {termLabel({ term, year: numericYear })}
                {!generated && ' · Remove the selected sections to change terms.'}
              </p>
            )}
            {saved?.needsReview && (
              <div className="notice form-stack">
                <p>The catalog changed after this schedule was saved. Review the remaining selections and replace any missing sections.</p>
                <label className="check-field">
                  <input type="checkbox" checked={reviewed} onChange={event => setReviewed(event.target.checked)} />
                  I reviewed the catalog changes
                </label>
              </div>
            )}
          </fieldset>
        </form>
        <p className="plan-summary">
          <span>{units} units</span>
          {checked?.result && (
            <span className={checked.result.valid ? 'summary-ok' : 'summary-error'}>
              {checked.result.valid ? 'No conflicts' : 'Schedule needs attention'}
            </span>
          )}
        </p>
        {!checked && <LoadingIndicator label="Checking your schedule…" />}
        <ErrorMessage message={checked?.error ?? null} />
        {checked?.error && <button className="text-button" onClick={() => setLastCheck(null)}>Retry schedule check</button>}
        {selectedCount > 0 ? (
          <ScheduleCalendar courses={displayedCourses} issues={issues}
            unavailableTimes={preferences?.unavailableTimes ?? []} daysOff={preferences?.daysOff ?? []} />
        ) : <p className="muted">Choose catalog sections to see them on the calendar.</p>}
      </section>

      <PlanIssueList issues={issues} />
      <PlanCourseList courses={displayedCourses} issues={issues} disabled={busy}
        onChooseSections={beginSelection} onRemoveSection={removeSection}
        onRemoveSuggestion={code => {
          setCourses(current => current.filter(course => course.courseId !== code))
          setSelection(null)
        }} />

      <section className="panel form-stack">
        <h2>Add course sections</h2>
        <div ref={pickerAnchor} tabIndex={-1}>
          {validYear ? sectionEditor : <p className="muted">Enter a valid year to browse sections.</p>}
        </div>
        {validYear && <ScheduleCourseSearch disabled={busy} onSelect={beginSelection} />}
      </section>
      <section className="panel form-stack">
        <ErrorMessage message={error} />
        {status && <p className="notice success" role="status">{status}</p>}
        {checked?.result?.valid === false && <p className="notice">This draft has errors. Complete missing components and resolve conflicts before using it as your schedule.</p>}
        <div className="actions">
          <button className="button primary" type="submit" form={editFormId}
            disabled={busy || !validYear || !name.trim()}>
            {action === 'save' ? 'Saving…' : checked?.result?.valid === false ? 'Save draft' : 'Save schedule'}
          </button>
          <Link className="button secondary" to="/preferences">Edit preferences</Link>
          {generated && saved && <Link className="button secondary" to={`/plans/${saved.id}`}>Open saved schedule</Link>}
          {!generated && saved && <button className="text-button" type="button" disabled={busy} onClick={handleDelete}>
            {action === 'delete' ? 'Deleting…' : 'Delete schedule'}
          </button>}
        </div>
      </section>
    </div>
  )
}
