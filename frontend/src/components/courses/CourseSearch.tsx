import { useState } from 'react'
import type { FormEvent } from 'react'
import { defaultCourseFilters } from '../../services/courseApi'
import type { CourseFilters } from '../../services/courseApi'
import { weekdays } from '../../types/MeetingTime'
import { requirementLabels } from '../../types/enums'
import Icon from '../common/Icon'
import ErrorMessage from '../common/ErrorMessage'

export default function CourseSearch({ onSearch }: { onSearch: (filters: CourseFilters) => void }) {
  const [filters, setFilters] = useState(defaultCourseFilters)
  const [error, setError] = useState('')

  function set(name: keyof CourseFilters, value: string) {
    setFilters(current => ({ ...current, [name]: value }))
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (filters.startTime && filters.endTime && filters.startTime >= filters.endTime) {
      setError('Enter an end time after the start time.')
      return
    }
    setError('')
    onSearch(filters)
  }

  return (
    <form className="panel form-stack" onSubmit={submit}>
      <div className="search-row">
        <label>Keyword
          <input type="search" placeholder="Course code, name, or topic" value={filters.query} onChange={event => set('query', event.target.value)} />
        </label>
        <button className="button primary"><Icon name="search" size={18} /> Search</button>
      </div>
      <div className="filter-grid">
        <label>Requirement<select value={filters.requirementType} onChange={event => set('requirementType', event.target.value)}>
          <option value="">All requirements</option>
          {Object.entries(requirementLabels).filter(([type]) => type !== 'PRE_MAJOR').map(([type, label]) => <option value={type} key={type}>{label}</option>)}
        </select></label>
        <label>Units<input type="number" min="0" step="any" placeholder="Any" value={filters.units} onChange={event => set('units', event.target.value)} /></label>
        <label>Meeting day<select value={filters.day} onChange={event => set('day', event.target.value)}>
          <option value="">Any day</option>{weekdays.map(day => <option key={day}>{day}</option>)}
        </select></label>
        <label>Earliest start<input type="time" value={filters.startTime} onChange={event => set('startTime', event.target.value)} /></label>
        <label>Latest end<input type="time" value={filters.endTime} onChange={event => set('endTime', event.target.value)} /></label>
      </div>
      {error && <ErrorMessage message={error} />}
      <button className="text-button" type="button" onClick={() => {
        setFilters(defaultCourseFilters)
        setError('')
        onSearch({ ...defaultCourseFilters })
      }}>Clear filters</button>
    </form>
  )
}
