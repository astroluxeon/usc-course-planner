import { useEffect, useState } from 'react'
import { Link, useLocation, useParams, useSearchParams } from 'react-router'
import ErrorMessage from '../components/common/ErrorMessage'
import LoadingIndicator from '../components/common/LoadingIndicator'
import ScheduleEditor from '../components/plans/ScheduleEditor'
import { errorMessage } from '../services/apiClient'
import { getPlan } from '../services/planApi'
import { useSchedulePreferences } from '../hooks/useSchedulePreferences'
import type { SavedPlan } from '../types/Plan'
import { termLabel } from '../utils/termUtils'
import { usePublishedTerms } from '../hooks/usePublishedTerms'

export default function SchedulePage() {
  const { planId } = useParams()
  const { search } = useLocation()
  return planId ? <SavedSchedule key={planId} planId={planId} /> : <NewSchedule key={search} />
}

function NewSchedule() {
  const { terms, termsError } = usePublishedTerms()
  const [params] = useSearchParams()
  const courseCode = params.get('course')
  const year = Number(params.get('year'))
  const initial = terms?.find(value => value.term === params.get('term') && value.year === year) ?? terms?.[0]
  const { preferences, preferencesError } = useSchedulePreferences()

  return (
    <>
      <div className="page-heading"><h1>New schedule</h1></div>
      <ErrorMessage message={preferencesError || termsError} />
      {!terms && !termsError && <LoadingIndicator label="Loading published semesters…" />}
      {terms?.length === 0 && <p className="notice">No current or next semester has published section data loaded.</p>}
      {initial && terms && <ScheduleEditor initialTerm={initial.term} initialYear={initial.year}
        initialCourseCode={courseCode ?? undefined} preferences={preferences} availableTerms={terms} />}
    </>
  )
}

function SavedSchedule({ planId }: { planId: string }) {
  const { terms, termsError } = usePublishedTerms()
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
      <ErrorMessage message={error || preferencesError || termsError} />
      {!plan && !error && <LoadingIndicator label="Loading your schedule…" />}
      {plan && state?.saved && <p className="notice success" role="status">Schedule saved.</p>}
      {plan && terms && <ScheduleEditor initialTerm={plan.term} initialYear={plan.year} initialSaved={plan} preferences={preferences} onSaved={setPlan} availableTerms={terms} />}
    </>
  )
}
