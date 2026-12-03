import { useEffect, useState } from 'react'
import { Link, useLocation, useParams, useSearchParams } from 'react-router'
import ErrorMessage from '../components/common/ErrorMessage'
import LoadingIndicator from '../components/common/LoadingIndicator'
import ScheduleEditor from '../components/plans/ScheduleEditor'
import { errorMessage } from '../services/apiClient'
import { getPlan } from '../services/planApi'
import { useSchedulePreferences } from '../hooks/useSchedulePreferences'
import type { SavedPlan } from '../types/Plan'
import { nextTerm, termLabel, terms } from '../utils/termUtils'

export default function SchedulePage() {
  const { planId } = useParams()
  const { search } = useLocation()
  return planId ? <SavedSchedule key={planId} planId={planId} /> : <NewSchedule key={search} />
}

function NewSchedule() {
  const [params] = useSearchParams()
  const courseCode = params.get('course')
  const term = terms.find(value => value === params.get('term'))
  const year = Number(params.get('year'))
  const validTerm = term && Number.isInteger(year) && year >= 1900 && year <= 2200
  const initial = validTerm ? { term, year } : nextTerm()
  const { preferences, preferencesError } = useSchedulePreferences()

  return (
    <>
      <div className="page-heading"><h1>New schedule</h1></div>
      <ErrorMessage message={preferencesError} />
      <ScheduleEditor initialTerm={initial.term} initialYear={initial.year}
        initialCourseCode={courseCode ?? undefined} preferences={preferences} />
    </>
  )
}

function SavedSchedule({ planId }: { planId: string }) {
  const { state } = useLocation()
  const [plan, setPlan] = useState<SavedPlan>()
  const [error, setError] = useState('')
  const { preferences, preferencesError } = useSchedulePreferences()

  useEffect(() => {
    const controller = new AbortController()
    getPlan(planId, controller.signal)
      .then(value => { if (!controller.signal.aborted) setPlan(value) })
      .catch(failure => { if (!controller.signal.aborted) setError(errorMessage(failure)) })
    return () => controller.abort()
  }, [planId])

  return (
    <>
      <div className="page-heading">
        <div>
          <Link to="/">Back to saved schedules</Link>
          <h1>{plan ? plan.name : 'Saved schedule'}</h1>
          {plan && <p>{termLabel(plan)}</p>}
        </div>
      </div>
      <ErrorMessage message={error || preferencesError} />
      {!plan && !error && <LoadingIndicator label="Loading your schedule…" />}
      {plan && state?.saved && <p className="notice success" role="status">Schedule saved.</p>}
      {plan && <ScheduleEditor initialTerm={plan.term} initialYear={plan.year} initialSaved={plan} preferences={preferences} onSaved={setPlan} />}
    </>
  )
}
