import type { Course } from '../../types/Course'
import type { Semester } from '../../types/Plan'
import { requirementLabels } from '../../types/enums'
import { termLabel } from '../../utils/termUtils'
import Icon from '../common/Icon'

export default function CourseCard({ course, semesters, onAdd }: {
  course: Course
  semesters: Semester[]
  onAdd?: (course: Course, index: number) => void
}) {
  return (
    <article className="panel course-card">
      <div className="course-card-top"><span className="course-code">{course.code}</span><span className={`badge tag-${course.requirementType.toLowerCase()}`}>{requirementLabels[course.requirementType]}</span></div>
      <h3>{course.name}</h3>
      <p className="muted">{course.units} {course.units === 1 ? 'unit' : 'units'}{course.department && ` · ${course.department}`}</p>
      <p>{course.description}</p>
      {course.meetingTimes?.length ? <ul className="meeting-times">
        {course.meetingTimes.map((time, index) => <li key={index}>{time.day} · {time.startTime}–{time.endTime}</li>)}
      </ul> : null}
      {onAdd && (
        <form className="add-course" onSubmit={event => {
          event.preventDefault()
          const fields = new FormData(event.currentTarget)
          onAdd(course, Number(fields.get('semester')))
        }}>
          <label><span className="visually-hidden">Semester for {course.code}</span>
            <select name="semester">{semesters.map((semester, index) => <option value={index} key={termLabel(semester)}>{termLabel(semester)}</option>)}</select>
          </label>
          <button className="button secondary small" aria-label={`Add ${course.code} to plan`}><Icon name="plus" size={16} /> Add to plan</button>
        </form>
      )}
    </article>
  )
}
