import type { Plan, PlannedCourse } from '../../types/Plan'
import { requirementLabels } from '../../types/enums'
import { semesterUnits, termLabel } from '../../utils/termUtils'

interface EditActions {
  remove: (semesterIndex: number, courseIndex: number) => void
  replace: (semesterIndex: number, courseIndex: number, alternativeIndex: number) => void
}

export default function ScheduleCalendar({ plan, edit }: { plan: Plan; edit?: EditActions }) {
  if (!plan.semesters.length) return <p className="muted">This plan has no semesters yet.</p>
  const rows = Math.max(1, ...plan.semesters.map(semester => semester.courses.length))

  return (
    <div className="schedule-scroll" tabIndex={0} role="region" aria-label="Semester course plan">
      <table className="schedule-table">
        <caption className="visually-hidden">{plan.name}</caption>
        <thead>
          <tr>{plan.semesters.map(semester => (
            <th scope="col" key={termLabel(semester)}>
              <span>{termLabel(semester)}</span>
              <small>{semesterUnits(semester)} units</small>
            </th>
          ))}</tr>
        </thead>
        <tbody>
          {Array.from({ length: rows }, (_, row) => (
            <tr key={row}>{plan.semesters.map((semester, column) => {
              const entry = semester.courses[row]
              return (
                <td key={termLabel(semester)}>
                  {entry ? <CourseCell entry={entry} remove={edit && (() => edit.remove(column, row))}
                    replace={edit && (index => edit.replace(column, row, index))} />
                    : row === 0 && <span className="muted">No courses planned</span>}
                </td>
              )
            })}</tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

function CourseCell({ entry, remove, replace }: {
  entry: PlannedCourse
  remove?: () => void
  replace?: (index: number) => void
}) {
  const { course } = entry
  return (
    <div className="plan-course">
      <div className="course-card-top">
        <strong className="course-code">{course.code}</strong>
        <span className={`badge tag-${course.requirementType.toLowerCase()}`}>{requirementLabels[course.requirementType]}</span>
      </div>
      <div className="plan-course-name">{course.name}</div>
      <p className="muted">{course.units} {course.units === 1 ? 'unit' : 'units'}</p>
      {entry.warnings?.length ? <ul className="warnings">{entry.warnings.map((warning, index) => <li key={index}>{warning}</li>)}</ul> : null}
      {entry.alternatives?.length ? (
        <details className="alternatives">
          <summary>Alternatives ({Math.min(2, entry.alternatives.length)})</summary>
          <ul>{entry.alternatives.slice(0, 2).map((alternative, index) => (
            <li key={alternative.id}>{alternative.code} · {alternative.name}
              {replace && <button className="text-button" type="button" onClick={() => replace(index)}>Use {alternative.code}</button>}
            </li>
          ))}</ul>
        </details>
      ) : null}
      {remove && <button className="text-button remove-course" type="button" onClick={remove} aria-label={`Remove ${course.code} from plan`}>Remove</button>}
    </div>
  )
}
