import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import ScheduleCalendar from '../components/plans/ScheduleCalendar'
import LoadingIndicator from '../components/common/LoadingIndicator'
import ErrorMessage from '../components/common/ErrorMessage'
import { usePlanner } from '../context/PlannerContext'
import { useAuth } from '../hooks/useAuth'
import { getPlan, savePlan } from '../services/planApi'
import { errorMessage } from '../services/apiClient'
import type { Plan } from '../types/Plan'
import { addCourse } from '../utils/planUtils'

export default function SchedulePage() {
  const { planId } = useParams()
  return <PlanView key={planId} planId={planId} />
}

function PlanView({ planId }: { planId: string | undefined }) {
  const { user } = useAuth()
  const { data, update } = usePlanner()
  const plan = data.plan?.id === planId ? data.plan : null
  const [loading, setLoading] = useState(Boolean(user && !plan))
  const [error, setError] = useState('')
  const [draft, setDraft] = useState<Plan | null>(null)
  const [saving, setSaving] = useState(false)
  const [notice, setNotice] = useState('')
  const visiblePlan = draft ?? plan

  useEffect(() => {
    if (!planId || plan || !user) return
    const controller = new AbortController()
    getPlan(planId, controller.signal)
      .then(result => { if (result && !controller.signal.aborted) update({ plan: result }) })
      .catch(failure => { if (!controller.signal.aborted) setError(errorMessage(failure)) })
      .finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [plan, planId, user, update])

  function withoutCourse(current: Plan, column: number, row: number): Plan {
    return { ...current, semesters: current.semesters.map((term, index) => index === column
      ? { ...term, courses: term.courses.filter((_, position) => position !== row) } : term) }
  }

  function remove(column: number, row: number) {
    if (visiblePlan) setDraft(withoutCourse(visiblePlan, column, row))
    setNotice('')
    setError('')
  }

  function replace(column: number, row: number, index: number) {
    const entry = visiblePlan?.semesters[column]?.courses[row]
    const alternative = entry?.alternatives?.[index]
    if (!visiblePlan || !entry || !alternative) return
    setError('')
    setNotice('')
    try {
      const next = addCourse(withoutCourse(visiblePlan, column, row), alternative, column, data.preferences, data.record, Boolean(visiblePlan.sample))
      const courses = next.semesters[column].courses
      const replacement = courses.pop()
      if (!replacement) return
      replacement.alternatives = [entry.course, ...(entry.alternatives ?? []).filter(course => course.id !== alternative.id)].slice(0, 2)
      courses.splice(row, 0, replacement)
      setDraft(next)
    } catch (failure) {
      setError(errorMessage(failure))
    }
  }

  async function save() {
    if (!draft) return
    setSaving(true)
    setError('')
    setNotice('')
    try {
      const saved = user ? await savePlan(draft) : draft
      update({ plan: saved })
      setDraft(null)
      setNotice(user ? 'Plan saved.' : 'Plan saved for this tab.')
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setSaving(false)
    }
  }

  return (
    <>
      <div className="page-heading split-heading">
        <div>
          <h1>{visiblePlan?.name ?? 'Schedule'}</h1>
          {visiblePlan && <p>{visiblePlan.sample ? 'Sample course data' : user ? 'Review courses by semester and save any changes.' : 'Guest plan · available in this tab'}</p>}
        </div>
        <Link className="button secondary" to="/">My schedules</Link>
      </div>
      {error && <ErrorMessage message={error} />}
      {notice && <p className="notice success" role="status">{notice}</p>}
      {loading && !visiblePlan ? <LoadingIndicator label="Loading the schedule…" /> : visiblePlan ? (
        <section className="panel">
          <div className="section-heading">
            <h2>Semester plan</h2>
            <div className="actions">
              <Link className="button secondary small" to="/preferences?view=courses">Search courses</Link>
              <Link className="button secondary small" to="/preferences">Preferences</Link>
              <Link className="button secondary small" to="/stars">Reschedule</Link>
              {draft && <>
                <button className="button secondary small" disabled={saving} onClick={() => { setDraft(null); setError('') }}>Discard changes</button>
                <button className="button primary small" disabled={saving} onClick={save}>{saving ? 'Saving…' : 'Save changes'}</button>
              </>}
            </div>
          </div>
          <ScheduleCalendar plan={visiblePlan} edit={saving ? undefined : { remove, replace }} />
        </section>
      ) : !error && (
        <section className="panel"><h2>Schedule unavailable</h2><p className="muted">Open your current plan from My schedules, or start a new one.</p>
          <Link className="button primary" to="/stars">New schedule</Link>
        </section>
      )}
    </>
  )
}
