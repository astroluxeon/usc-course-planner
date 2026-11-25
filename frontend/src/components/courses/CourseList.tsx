import type { Course } from '../../types/Course'
import type { Semester } from '../../types/Plan'
import CourseCard from './CourseCard'

export default function CourseList({ courses, semesters, onAdd }: {
  courses: Course[]
  semesters: Semester[]
  onAdd?: (course: Course, index: number) => void
}) {
  return (
    <section aria-labelledby="results-heading">
      <div className="section-heading results-heading"><h2 id="results-heading">Results</h2><span className="muted" role="status">{courses.length} {courses.length === 1 ? 'course' : 'courses'}</span></div>
      {courses.length ? <div className="course-grid">
        {courses.map(course => <CourseCard key={course.id} course={course} semesters={semesters} onAdd={onAdd} />)}
      </div> : <p className="panel muted">No courses match these filters. Try a different keyword or broaden your search.</p>}
    </section>
  )
}
