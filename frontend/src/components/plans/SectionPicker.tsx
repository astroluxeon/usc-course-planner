import { useEffect, useId, useState } from 'react'
import type { FormEvent } from 'react'
import { getCourse, getCourseSections, searchCourses } from '../../services/courseApi'
import { errorMessage } from '../../services/apiClient'
import type { CourseDetail, CourseSearchResult } from '../../types/Course'
import type { SectionType, Term } from '../../types/enums'
import type { CatalogSection } from '../../types/Section'
import { groupSections, sectionLabel } from '../../utils/sectionUtils'
import { termLabel } from '../../utils/termUtils'
import { titleCase } from '../../utils/timeUtils'
import ErrorMessage from '../common/ErrorMessage'
import LoadingIndicator from '../common/LoadingIndicator'

export function ScheduleCourseSearch({ disabled, onSelect }: {
  disabled: boolean
  onSelect: (code: string) => void
}) {
  const [query, setQuery] = useState('')
  const [search, setSearch] = useState<{ query: string }>()
  const [results, setResults] = useState<CourseSearchResult[]>()
  const [error, setError] = useState('')

  useEffect(() => {
    if (!search) return
    const controller = new AbortController()
    searchCourses({ query: search.query }, controller.signal)
      .then(courses => { if (!controller.signal.aborted) setResults(courses) })
      .catch(failure => { if (!controller.signal.aborted) setError(errorMessage(failure)) })
    return () => controller.abort()
  }, [search])

  function submit(event: FormEvent) {
    event.preventDefault()
    if (disabled || !query.trim()) return
    setResults(undefined)
    setError('')
    setSearch({ query: query.trim() })
  }

  return (
    <div className="form-stack">
      <form className="planner-fields" onSubmit={submit}>
        <label>Course code or keyword<input type="search" disabled={disabled} required value={query} onChange={event => setQuery(event.target.value)} /></label>
        <button className="button secondary" disabled={disabled || !query.trim()}>Search catalog</button>
      </form>
      <ErrorMessage message={error} />
      {search && !results && !error && <LoadingIndicator label="Searching the catalog…" />}
      {results?.length === 0 && <p>No courses match this search.</p>}
      {results && results.length > 0 && (
        <div className="form-stack">
          {results.length > 15 && <p className="muted">Showing the first 15 matches. Enter a more specific keyword to narrow the results.</p>}
          <ul className="planner-list">
            {results.slice(0, 15).map(course => (
              <li key={course.courseID}>
                <button className="text-button" type="button" disabled={disabled} onClick={() => onSelect(course.courseID)}>
                  {course.courseID} · {course.courseName}
                </button>
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  )
}

interface PickerProps {
  code: string
  disabled: boolean
  term: Term
  year: number
  selectedIds: string[]
  replacing: boolean
  onApply: (course: CourseDetail, sections: CatalogSection[]) => void
  onCancel: () => void
}

export default function SectionPicker({
  code, term, year, disabled, selectedIds, replacing, onApply, onCancel,
}: PickerProps) {
  const selectId = useId()
  const [options, setOptions] = useState<{ course: CourseDetail; sections: CatalogSection[] }>()
  const [chosen, setChosen] = useState<Partial<Record<SectionType, string>>>({})
  const [error, setError] = useState('')

  useEffect(() => {
    const controller = new AbortController()
    Promise.all([getCourse(code, controller.signal), getCourseSections(code, term, year, controller.signal)])
      .then(([course, sections]) => { if (!controller.signal.aborted) setOptions({ course, sections }) })
      .catch(failure => { if (!controller.signal.aborted) setError(errorMessage(failure)) })
    return () => controller.abort()
  }, [code, term, year])

  const byType = groupSections(options?.sections ?? [], section => section.type)
  const pickedFor = (type: SectionType) => chosen[type] ?? String(byType.get(type)?.find(section => selectedIds.includes(String(section.sectionId)))?.sectionId ?? '')
  const selected = options?.sections.filter(section => pickedFor(section.type) === String(section.sectionId)) ?? []
  const missing = [...byType.keys()].filter(type => !pickedFor(type))
  const complete = byType.size > 0 && missing.length === 0

  return (
    <form className="form-stack section-picker" onSubmit={event => {
      event.preventDefault()
      if (!disabled && options && complete) onApply(options.course, selected)
    }}>
      <div className="split-heading">
        <h3>{replacing ? 'Swap for' : 'Sections for'} {code} · {termLabel({ term, year })}</h3>
        <button className="text-button" type="button" disabled={disabled} onClick={onCancel}>Close section choices</button>
      </div>
      <ErrorMessage message={error} />
      {!options && !error && <LoadingIndicator label="Loading sections…" />}
      {options && (
        <>
          <p>{options.course.courseName} · {options.course.units} units</p>
          {options.sections.length === 0 && <p>No catalog sections are available for this term.</p>}
          {[...byType].map(([type, sections]) => (
            <div className="planner-field" key={type}>
              <label htmlFor={`${selectId}-${type}`}>{titleCase(type)}</label>
              <select id={`${selectId}-${type}`} disabled={disabled} value={pickedFor(type)} onChange={event => setChosen(current => ({ ...current, [type]: event.target.value }))}>
                <option value="">No {type.toLowerCase()} selected</option>
                {sections.map(section => <option key={section.sectionId} value={section.sectionId}>{sectionLabel(section)}</option>)}
              </select>
            </div>
          ))}
          {options.sections.length > 0 && (
            <>
            {missing.length > 0 && <p role="status">Choose a section for each listed component: {missing.map(titleCase).join(', ')}.</p>}
            <button className="button primary" disabled={disabled || !complete}>
              Apply sections
            </button>
            </>
          )}
        </>
      )}
    </form>
  )
}
