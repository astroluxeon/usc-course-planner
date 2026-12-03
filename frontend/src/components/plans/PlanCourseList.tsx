import type { PlanIssue } from '../../types/PlanCheck'
import type { PlanViewCourse } from '../../types/PlanView'
import { formatRange, shortDay, titleCase } from '../../utils/timeUtils'

interface PlanCourseListProps {
  courses: PlanViewCourse[]
  issues: PlanIssue[]
  disabled: boolean
  onChooseSections: (courseId: string, replaceCourseId: string) => void
  onRemoveSection: (courseId: string, sectionId: string) => void
  onRemoveSuggestion: (courseId: string) => void
}

export default function PlanCourseList({
  courses, issues, disabled, onChooseSections, onRemoveSection, onRemoveSuggestion,
}: PlanCourseListProps) {
  return (
    <section className="card form-stack">
      <h2>Courses</h2>
      {courses.length === 0 && <p className="muted">Search the catalog below to add sections to this schedule.</p>}
      <ul className="plan-course-list">
        {courses.map(course => {
          const hasError = issues.some(issue => issue.severity === 'ERROR' && issue.courseIds.some(code => code.toUpperCase() === course.courseId.toUpperCase()))
          return (
            <li key={course.courseId} className={hasError ? 'plan-course plan-course-error' : 'plan-course'}>
              <div className="plan-course-header">
                <strong>{course.courseId}</strong>
                <span className="plan-course-name">{course.name}</span>
                <span className="plan-course-units">{course.units ?? '–'} units</span>
              </div>
              {course.requirementType && (
                <span className={`tag tag-${course.requirementType.toLowerCase()}`}>
                  {course.requirementName ?? course.requirementType}
                </span>
              )}
              {course.sections.length === 0 ? (
                <p className="muted">Tentative suggestion · No section selected</p>
              ) : (
                <ul className="planner-list">
                  {course.sections.map(section => (
                    <li key={section.sectionId} className="split-heading">
                      <p>
                        {section.type && `${titleCase(section.type)} `}#{section.sectionId}
                        {' · '}{section.instructor && `${section.instructor} · `}
                        {section.meetings === undefined ? 'Meeting times unavailable' :
                          section.meetings.map(meeting => meeting.start && meeting.end && meeting.days.length
                            ? [meeting.days.map(shortDay).join('/'), formatRange(meeting.start, meeting.end), meeting.location].filter(Boolean).join(' ')
                            : 'Time TBA').join(', ') || 'Time TBA'}
                      </p>
                      <button className="text-button" type="button" disabled={disabled}
                        aria-label={`Remove ${course.courseId} section ${section.sectionId}`}
                        onClick={() => onRemoveSection(course.courseId, section.sectionId)}>Remove</button>
                    </li>
                  ))}
                </ul>
              )}
              <div className="actions">
                <button className="button secondary small" type="button" disabled={disabled}
                  onClick={() => onChooseSections(course.courseId, course.courseId)}>
                  {course.sections.length ? 'Change sections' : 'Choose sections'}
                </button>
                {course.sections.length === 0 && (
                  <button className="text-button" type="button" disabled={disabled}
                    onClick={() => onRemoveSuggestion(course.courseId)}>Remove suggestion</button>
                )}
                {course.alternativeCourseIds?.filter(code => !courses.some(item => item.courseId === code)).map(code => (
                  <button key={code} className="button secondary small" type="button" disabled={disabled}
                    onClick={() => onChooseSections(code, course.courseId)}>Swap for {code}</button>
                ))}
              </div>
            </li>
          )
        })}
      </ul>
    </section>
  )
}
