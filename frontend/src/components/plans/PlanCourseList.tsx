import type { PlanIssue } from '../../types/PlanCheck'
import type { PlanViewCourse } from '../../types/PlanView'
import { formatRange, shortDay } from '../../utils/timeUtils'

interface PlanCourseListProps {
  courses: PlanViewCourse[]
  issues: PlanIssue[]
  onSwap: (courseId: string, alternative: PlanViewCourse) => void
}

function meetingSummary(course: PlanViewCourse): string {
  const parts = course.sections.flatMap((s) =>
    (s.meetings ?? []).map((m) =>
      m.start && m.end && m.days.length > 0
        ? `${m.days.map(shortDay).join('/')} ${formatRange(m.start, m.end)}`
        : 'TBA',
    ),
  )
  return parts.length > 0 ? parts.join(', ') : 'No section chosen'
}

export default function PlanCourseList({ courses, issues, onSwap }: PlanCourseListProps) {
  // Lists the term's courses with their requirement tag, flags problems, and offers alternatives.
  return (
    <section className="card" aria-labelledby="plan-courses-heading">
      <h2 id="plan-courses-heading">Courses</h2>
      <ul className="plan-course-list">
        {courses.map((course) => {
          const courseIssues = issues.filter((i) => i.courseIds.includes(course.courseId))
          const hasError = courseIssues.some((i) => i.severity === 'ERROR')
          return (
            <li key={course.courseId} className={hasError ? 'plan-course plan-course-error' : 'plan-course'}>
              <div className="plan-course-header">
                <strong>{course.courseId}</strong>
                <span className="plan-course-name">{course.name}</span>
                <span className="plan-course-units">{course.units ?? '–'} units</span>
              </div>
              <div className="plan-course-meta">
                {course.requirementType && (
                  <span className={`tag tag-${course.requirementType.toLowerCase()}`}>
                    {course.requirementName ?? course.requirementType}
                  </span>
                )}
                <span>{meetingSummary(course)}</span>
                {hasError && <span className="plan-course-flag">Has a conflict</span>}
              </div>
              {course.alternatives.length > 0 && (
                <div className="alternatives">
                  <span className="hint">Alternatives:</span>
                  {course.alternatives.map((alt) => (
                    <button
                      key={alt.courseId}
                      type="button"
                      className="button-secondary"
                      title={`${alt.name}: ${meetingSummary(alt)}`}
                      onClick={() => onSwap(course.courseId, alt)}
                    >
                      Swap for {alt.courseId}
                      <span className="alternative-detail">{meetingSummary(alt)}</span>
                    </button>
                  ))}
                </div>
              )}
            </li>
          )
        })}
      </ul>
    </section>
  )
}
