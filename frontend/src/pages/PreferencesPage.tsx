import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import PreferencesForm from '../components/preferences/PreferencesForm'
import CourseSearch from '../components/courses/CourseSearch'
import CourseList from '../components/courses/CourseList'
import ErrorMessage from '../components/common/ErrorMessage'
import LoadingIndicator from '../components/common/LoadingIndicator'
import { usePlanner } from '../context/PlannerContext'
import { useAuth } from '../hooks/useAuth'
import { createSamplePlan, sampleRecord, searchSampleCourses } from '../data/sample'
import { getAcademicRecord } from '../services/academicRecordApi'
import { ApiError, errorMessage } from '../services/apiClient'
import { defaultCourseFilters, searchCourses } from '../services/courseApi'
import type { CourseFilters } from '../services/courseApi'
import { generatePlan } from '../services/planApi'
import { getPreferences, savePreferences } from '../services/preferencesApi'
import type { Course } from '../types/Course'
import type { Preferences } from '../types/Preferences'
import { addCourse } from '../utils/planUtils'
import { termLabel, upcomingTerms } from '../utils/termUtils'

export default function PreferencesPage() {
  const [params] = useSearchParams()
  const catalog = params.get('view') === 'courses'
  return (
    <>
      <div className="page-heading">
        <h1>{catalog ? 'Course search' : 'Scheduling preferences'}</h1>
        <p>{catalog ? 'Explore course names, descriptions, and meeting times across departments.' : 'Set your unit limit, block unavailable times, and choose courses to prioritize or avoid.'}</p>
      </div>
      {catalog ? <Catalog /> : <PreferencesEditor />}
    </>
  )
}

function PreferencesEditor() {
  const { user } = useAuth()
  const { data, update } = usePlanner()
  const [loading, setLoading] = useState(Boolean(user))
  const [working, setWorking] = useState<'save' | 'generate' | null>(null)
  const [error, setError] = useState('')
  const [saved, setSaved] = useState(false)
  const request = useRef<AbortController | null>(null)
  const navigate = useNavigate()
  const sample = !user && data.sample
  const record = data.record ?? (sample ? sampleRecord : null)

  useEffect(() => {
    if (!user) return
    const controller = new AbortController()
    Promise.allSettled([getPreferences(controller.signal), getAcademicRecord(controller.signal)])
      .then(([preferences, academic]) => {
        if (controller.signal.aborted) return
        if (preferences.status === 'fulfilled' && preferences.value) update({ preferences: preferences.value })
        if (academic.status === 'fulfilled' && academic.value) update({ record: academic.value })
        const failed = [preferences, academic].find(result => result.status === 'rejected')
        if (failed?.status === 'rejected') setError(errorMessage(failed.reason))
        setLoading(false)
      })
    return () => controller.abort()
  }, [user, update])

  useEffect(() => () => request.current?.abort(), [])

  async function submit(preferences: Preferences, generate: boolean) {
    setSaved(false)
    setError('')
    if (generate && !record) {
      setError('Upload your STARS report before generating a plan.')
      return
    }

    const controller = new AbortController()
    request.current = controller
    setWorking(generate ? 'generate' : 'save')
    try {
      if (!generate) {
        if (user) await savePreferences(preferences)
        if (!controller.signal.aborted) {
          update({ preferences })
          setSaved(true)
        }
        return
      }
      if (!record) return
      const plan = sample
        ? createSamplePlan(preferences)
        : await generatePlan(record.id, preferences, controller.signal)
      if (!plan.semesters.some(semester => semester.courses.length)) {
        throw new Error('No plan fits these preferences. Try increasing the unit limit or loosening your restrictions.')
      }
      if (!controller.signal.aborted) {
        update({ preferences, plan })
        navigate(`/plans/${encodeURIComponent(plan.id)}`)
      }
    } catch (failure) {
      if (controller.signal.aborted) return
      setError(failure instanceof ApiError && failure.status === 422
        ? 'No plan fits these preferences. Try increasing the unit limit or loosening your restrictions.'
        : errorMessage(failure))
    } finally {
      if (!controller.signal.aborted) setWorking(null)
    }
  }

  return (
    <>
      {sample && <p className="notice">You’re planning with a sample academic record.</p>}
      {!loading && !record && <p className="notice"><Link to="/stars">Upload a STARS report</Link> to generate a plan. You can set your preferences now.</p>}
      {error && <ErrorMessage message={error} />}
      {saved && <p className="notice success" role="status">Preferences saved{user ? '.' : ' for this tab.'}</p>}
      {loading ? <LoadingIndicator label="Loading preferences…" /> : (
        <PreferencesForm initial={data.preferences} busy={working !== null} generating={working === 'generate'} onSubmit={submit} />
      )}
      {working === 'generate' && <LoadingIndicator label="Building your course plan…" />}
    </>
  )
}

function Catalog() {
  const { user } = useAuth()
  const { data, update } = usePlanner()
  const [sample, setSample] = useState(!user && Boolean(data.plan?.sample || data.sample))
  const [filters, setFilters] = useState(defaultCourseFilters)
  const [courses, setCourses] = useState<Course[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [actionError, setActionError] = useState('')
  const [notice, setNotice] = useState('')
  const semesters = data.plan?.semesters.length ? data.plan.semesters : upcomingTerms()

  useEffect(() => {
    if (sample) return
    const controller = new AbortController()
    searchCourses(filters, controller.signal)
      .then(result => { if (!controller.signal.aborted) setCourses(result) })
      .catch(failure => { if (!controller.signal.aborted) setError(errorMessage(failure)) })
      .finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [filters, sample])

  function search(next: CourseFilters) {
    setError('')
    setLoading(!sample)
    setFilters({ ...next })
  }

  function switchCatalog() {
    setError('')
    setActionError('')
    setNotice('')
    setLoading(sample)
    setSample(!sample)
  }

  function add(course: Course, index: number) {
    setNotice('')
    setActionError('')
    try {
      const plan = addCourse(data.plan, course, index, data.preferences, data.record, sample)
      update({ plan })
      const semester = plan.semesters[index]
      const warnings = semester.courses.at(-1)?.warnings ?? []
      setNotice(`Added ${course.code} to ${termLabel(semester)}.${warnings.length ? ' Review the flagged issues in your plan.' : ''}`)
    } catch (failure) {
      setActionError(errorMessage(failure))
    }
  }

  return (
    <>
      <CourseSearch onSearch={search} />
      {sample && <p className="notice">Showing an example catalog.</p>}
      {error && <ErrorMessage message={error} />}
      {!user && (sample || error) && (
        <button className="text-button catalog-switch" onClick={switchCatalog}>{sample ? 'Use live catalog' : 'Browse sample courses'}</button>
      )}
      {actionError && <ErrorMessage message={actionError} />}
      {notice && data.plan && <p className="notice success" role="status">
        {notice} <Link to={`/plans/${encodeURIComponent(data.plan.id)}`}>View plan</Link>
      </p>}
      {!sample && loading ? <LoadingIndicator label="Searching courses…" /> : (sample || !error) && (
        <CourseList courses={sample ? searchSampleCourses(filters) : courses} semesters={semesters} onAdd={user ? undefined : add} />
      )}
    </>
  )
}
