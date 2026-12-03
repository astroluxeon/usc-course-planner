import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import ErrorMessage from '../components/common/ErrorMessage'
import LoadingIndicator from '../components/common/LoadingIndicator'
import { useAuth } from '../hooks/useAuth'
import { getCourseEligibility } from '../services/academicRecordApi'
import { ApiError, errorMessage } from '../services/apiClient'
import { getCourse } from '../services/courseApi'
import type { CourseEligibility } from '../types/AcademicRecord'
import type { CourseDetail } from '../types/Course'
import { groupSections, sectionLabel } from '../utils/sectionUtils'
import { termLabel, termNumbers } from '../utils/termUtils'
import { titleCase } from '../utils/timeUtils'

export default function CourseDetailPage() {
  const { courseCode } = useParams()
  return <CourseDetailView key={courseCode} courseCode={courseCode ?? ''} />
}

function CourseDetailView({ courseCode }: { courseCode: string }) {
  const { user } = useAuth()
  const [course, setCourse] = useState<CourseDetail>()
  const [error, setError] = useState('')
  const [assumeCompleted, setAssumeCompleted] = useState(true)
  const [eligibility, setEligibility] = useState<CourseEligibility>()
  const [eligibilityError, setEligibilityError] = useState('')
  const [needsRecord, setNeedsRecord] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    getCourse(courseCode, controller.signal)
      .then(value => { if (!controller.signal.aborted) setCourse(value) })
      .catch(failure => { if (!controller.signal.aborted) setError(errorMessage(failure)) })
    return () => controller.abort()
  }, [courseCode])

  useEffect(() => {
    if (!user || !course) return
    const controller = new AbortController()
    getCourseEligibility(course.courseID, assumeCompleted, controller.signal)
      .then(value => { if (!controller.signal.aborted) setEligibility(value) })
      .catch(failure => {
        if (controller.signal.aborted) return
        if (failure instanceof ApiError && failure.status === 404) setNeedsRecord(true)
        else setEligibilityError(errorMessage(failure))
      })
    return () => controller.abort()
  }, [user, course, assumeCompleted])

  if (!course) return error ? <ErrorMessage message={error} /> : <LoadingIndicator label="Loading course details…" />

  const sectionsByTerm = groupSections(course.sections, section => section.year * 10 + termNumbers[section.term])
  const termCodes = [...sectionsByTerm.keys()].sort((a, b) => b - a)
  const planQuery = new URLSearchParams({ course: course.courseID })
  const status = { COMPLETED: 'Completed', INPROGRESS: 'In progress', TRANSFERRED: 'Transferred' }

  return (
    <>
      <div className="page-heading">
        <div>
          <Link to="/courses">Back to course search</Link>
          <h1>{course.courseID}</h1>
          <p>{course.courseName} · {course.units} units</p>
        </div>
      </div>
      <section className="panel form-stack">
        {course.description && <p>{course.description}</p>}
        {course.tags.length > 0 && <p>{course.tags.join(' · ')}</p>}
        <h2>Prerequisites</h2>
        {course.prerequisiteCourseIds.length ? (
          <p className="actions">
            {course.prerequisiteCourseIds.map(code => <Link key={code} to={`/courses/${encodeURIComponent(code)}`}>{code}</Link>)}
          </p>
        ) : <p>None listed in the catalog.</p>}
      </section>
      <section className="panel form-stack">
        <h2>Eligibility</h2>
        {!user ? (
          <Link to="/login" state={{ returnTo: `/courses/${encodeURIComponent(course.courseID)}` }}>Sign in to check eligibility</Link>
        ) : needsRecord ? <Link to="/stars">Upload a STARS report to check eligibility</Link> : (
          <>
            <label className="check-field">
              <input type="checkbox" checked={assumeCompleted} onChange={event => {
                setEligibility(undefined)
                setEligibilityError('')
                setAssumeCompleted(event.target.checked)
              }} />
              Count in-progress courses toward prerequisites
            </label>
            <ErrorMessage message={eligibilityError} />
            {eligibility ? (
              <div role="status">
                <p>{eligibility.recordedStatus ? 'Already on your academic record'
                  : eligibility.missingPrerequisiteCourseIds.length > 0 ? 'Prerequisites missing' : 'Prerequisites met'}</p>
                {eligibility.recordedStatus && <p>On your record as {status[eligibility.recordedStatus].toLowerCase()}.</p>}
                {!eligibility.recordedStatus && eligibility.missingPrerequisiteCourseIds.length > 0 && <p>Still needed: {eligibility.missingPrerequisiteCourseIds.join(', ')}</p>}
              </div>
            ) : !eligibilityError && <LoadingIndicator label="Checking eligibility…" />}
          </>
        )}
      </section>
      <section className="panel form-stack">
        <h2>Sections</h2>
        {termCodes.length === 0 && <p>No sections are listed for this course.</p>}
        {termCodes.map(code => {
          const sections = sectionsByTerm.get(code) ?? []
          const { term, year } = sections[0]
          const params = new URLSearchParams(planQuery)
          params.set('term', term)
          params.set('year', String(year))
          const target = `/plans/new?${params}`
          return (
            <section key={code} className="form-stack">
              <div className="split-heading">
                <h3>{termLabel({ term, year })}</h3>
                <Link className="button secondary small" to={target}>
                  {user ? 'Start a schedule with this course' : 'Sign in to plan this course'}
                </Link>
              </div>
              <ul className="planner-list">
                {sections.map(section => (
                  <li key={section.sectionId}>
                    <strong>{titleCase(section.type)}</strong>
                    <p>{sectionLabel(section)}{section.capacity !== null ? ` · Capacity ${section.capacity}` : ''}</p>
                  </li>
                ))}
              </ul>
            </section>
          )
        })}
      </section>
    </>
  )
}
