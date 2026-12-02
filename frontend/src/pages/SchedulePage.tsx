import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import ErrorMessage from '../components/common/ErrorMessage'
import LoadingIndicator from '../components/common/LoadingIndicator'
import PlanCourseList from '../components/plans/PlanCourseList'
import PlanIssueList from '../components/plans/PlanIssueList'
import ScheduleCalendar from '../components/plans/ScheduleCalendar'
import { SAMPLE_PLAN } from '../data/samplePlan'
import { checkPlan } from '../services/planCheckApi'
import { getPreferences, isNotSignedIn, loadGuestPreferences } from '../services/preferencesApi'
import type { PlanCheckResponse } from '../types/PlanCheck'
import type { PlanView, PlanViewCourse } from '../types/PlanView'
import type { Preferences } from '../types/Preferences'

/** Where the generate flow leaves a plan for this page. Falls back to the sample plan. */
function loadPlan(planId: string | undefined): PlanView {
  try {
    const raw = planId ? sessionStorage.getItem(`plan:${planId}`) : null
    if (raw) return JSON.parse(raw) as PlanView
  } catch {
    // Fall through to the sample.
  }
  return SAMPLE_PLAN
}

/** Replaces a course with one of its alternatives; the old course becomes an alternative so it can be swapped back. */
function swap(courses: PlanViewCourse[], courseId: string, alternative: PlanViewCourse): PlanViewCourse[] {
  return courses.map((course) => {
    if (course.courseId !== courseId) return course
    const others = course.alternatives.filter((a) => a.courseId !== alternative.courseId)
    return { ...alternative, alternatives: [{ ...course, alternatives: [] }, ...others] }
  })
}

export default function SchedulePage() {
  const { planId } = useParams()
  return <ScheduleView key={planId ?? 'sample'} planId={planId} />
}

function ScheduleView({ planId }: { planId: string | undefined }) {
  // Remount when the route changes so the previous plan and its checks cannot leak into this one.
  const [plan] = useState(() => loadPlan(planId))
  const [courses, setCourses] = useState(plan.courses)
  const [preferences, setPreferences] = useState<Preferences | null>(null)
  const [guest, setGuest] = useState(false)
  const [loadError, setLoadError] = useState<string | null>(null)
  // The latest check and the course list it was for; a mismatch means a check is in flight.
  const [check, setCheck] = useState<{
    courses: PlanViewCourse[]
    result: PlanCheckResponse | null
    error: string | null
  } | null>(null)

  useEffect(() => {
    getPreferences()
      .then(setPreferences)
      .catch((e: unknown) => {
        if (isNotSignedIn(e)) {
          setGuest(true)
          setPreferences(loadGuestPreferences())
        } else {
          setLoadError(e instanceof Error ? e.message : 'Could not load your preferences.')
        }
      })
  }, [])

  // Re-check after every swap. Signed-in students' saved preferences are applied by the server.
  useEffect(() => {
    if (!preferences) return
    let cancelled = false
    checkPlan({
      courses: courses.map(({ courseId, name, units, sections }) => ({ courseId, name, units, sections })),
      preferences: guest ? preferences : undefined,
    })
      .then((result) => {
        if (!cancelled) setCheck({ courses, result, error: null })
      })
      .catch((e: unknown) => {
        if (cancelled) return
        const message = isNotSignedIn(e)
          ? 'Log in to check this schedule for conflicts.'
          : e instanceof Error
            ? e.message
            : 'Could not check this schedule.'
        setCheck({ courses, result: null, error: message })
      })
    return () => {
      cancelled = true
    }
  }, [courses, preferences, guest])

  const checking = preferences !== null && check?.courses !== courses
  const result = check?.courses === courses ? check.result : null
  const error = loadError ?? (check?.courses === courses ? check.error : null)
  const issues = result?.issues ?? []
  const errorCount = issues.filter((i) => i.severity === 'ERROR').length
  const totalUnits = result?.totalUnits ?? courses.reduce((sum, c) => sum + (c.units ?? 0), 0)

  // The check response fills in names, units and meeting times from the catalog, so a plan that
  // only has course and section ids can still be drawn. It is in request order; only use it when
  // it belongs to the current course list.
  const resolved = check?.courses === courses ? result?.courses : undefined
  const displayCourses: PlanViewCourse[] = courses.map((course, i) => {
    const filled = resolved?.[i]
    if (!filled) return course
    return { ...course, name: course.name ?? filled.name, units: course.units ?? filled.units, sections: filled.sections }
  })

  return (
    <>
      <div className="page-heading">
        <div>
          <h1>{plan.title}</h1>
          <p className="plan-summary">
            <span>{totalUnits} units</span>
            {checking ? (
              <span>Checking for conflicts…</span>
            ) : result ? (
              <span className={errorCount > 0 ? 'summary-error' : 'summary-ok'}>
                {errorCount > 0 ? `${errorCount} conflict${errorCount === 1 ? '' : 's'}` : 'No conflicts'}
              </span>
            ) : null}
          </p>
        </div>
        <Link to="/preferences" className="button-link">
          Edit preferences
        </Link>
      </div>

      {plan.isSample && (
        <p className="hint">Showing a sample plan until plan generation is connected to this page.</p>
      )}
      <ErrorMessage message={error} />
      {!preferences && !error && <LoadingIndicator />}

      <ScheduleCalendar
        courses={displayCourses}
        issues={issues}
        unavailableTimes={preferences?.unavailableTimes ?? []}
        daysOff={preferences?.daysOff ?? []}
      />
      <PlanIssueList issues={issues} />
      <PlanCourseList
        courses={displayCourses}
        issues={issues}
        onSwap={(courseId, alternative) => setCourses((current) => swap(current, courseId, alternative))}
      />
    </>
  )
}
