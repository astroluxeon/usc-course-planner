import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import type { FormEvent } from 'react'
import { searchCourses } from '../services/courseApi'
import type {
  CourseSearchFilters,
  CourseSearchResult,
} from '../types/Course'
import type { Term } from '../types/enums'
import './CourseSearchPage.css'

export default function CourseSearchPage() {
  const [query, setQuery] = useState('')
  const [department, setDepartment] = useState('')
  const [term, setTerm] = useState<Term | ''>('')

  const [filters, setFilters] = useState<CourseSearchFilters>({})
  const [courses, setCourses] = useState<CourseSearchResult[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    const controller = new AbortController()

    async function loadCourses() {
      setLoading(true)
      setError('')
      setCourses([])

      try {
        const results = await searchCourses(filters, controller.signal)

        if (!controller.signal.aborted) {
          setCourses(results)
        }
      } catch (error: unknown) {
        if (!controller.signal.aborted) {
          setError(
            error instanceof Error
              ? error.message
              : 'Unable to load courses.',
          )
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false)
        }
      }
    }

    void loadCourses()

    return () => controller.abort()
  }, [filters])

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    setFilters({
      query,
      department,
      ...(term ? { term } : {}),
    })
  }

  function clearFilters() {
    setQuery('')
    setDepartment('')
    setTerm('')
    setFilters({})
  }

  return (
    <section className="course-search">
      <h1>Course Search</h1>
      <p>Find courses by keyword, department, and offered term.</p>

      <form className="course-search__form" onSubmit={handleSubmit}>
        <label>
          Keyword
          <input
            type="search"
            placeholder="Course ID, name, or description"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
        </label>

        <label>
          Department
          <input
            type="text"
            placeholder="For example, CSCI"
            value={department}
            onChange={(event) => setDepartment(event.target.value)}
          />
        </label>

        <label>
          Offered term
          <select
            value={term}
            onChange={(event) => setTerm(event.target.value as Term | '')}
          >
            <option value="">All terms</option>
            <option value="FALL">Fall</option>
            <option value="SPRING">Spring</option>
            <option value="SUMMER">Summer</option>
          </select>
        </label>

        <div className="course-search__actions">
          <button type="submit">Search</button>
          <button type="button" onClick={clearFilters}>
            Clear filters
          </button>
        </div>
      </form>

      <div aria-live="polite" role="status">
        {loading && <p>Loading courses…</p>}

        {!loading && !error && (
          <p>
            {courses.length} {courses.length === 1 ? 'course' : 'courses'} found
          </p>
        )}
      </div>

      {error && <p role="alert">{error}</p>}

      {!loading && !error && courses.length === 0 && (
        <p>No courses match your filters. Try a different search.</p>
      )}

      {!loading && !error && (
        <ul className="course-search__results">
          {courses.map((course) => (
            <li key={course.courseID} className="course-search__card">
              <div className="course-search__card-heading">
                <span className="course-search__code">{course.courseID}</span>
                <span>{course.units} units</span>
              </div>

              <h2><Link className="heading-link" to={`/courses/${encodeURIComponent(course.courseID)}`}>{course.courseName}</Link></h2>
              <p>{course.description || 'No description available.'}</p>

              <div className="course-search__tags">
                <span>{course.department}</span>
                {course.offeredTerms.map((offeredTerm) => (
                  <span key={offeredTerm}>{offeredTerm}</span>
                ))}
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}