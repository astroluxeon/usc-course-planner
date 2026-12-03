import { useId } from 'react'
import type { Term } from '../../types/enums'
import { termLabel, termNumbers } from '../../utils/termUtils'
import type { PublishedTerm } from '../../hooks/usePublishedTerms'

export default function TermFields({ term, year, onChange, options }: {
  term: Term
  year: string
  onChange: (value: PublishedTerm) => void
  options: PublishedTerm[]
}) {
  const termId = useId()
  return (
    <>
      <div className="planner-field">
        <label htmlFor={termId}>Semester</label>
        <select id={termId} value={Number(year) * 10 + termNumbers[term]} onChange={event => {
          const selected = options.find(option => option.termCode === Number(event.target.value))
          if (selected) onChange(selected)
        }}>
          {options.map(value => <option key={value.termCode} value={value.termCode}>{termLabel(value)}</option>)}
        </select>
      </div>
    </>
  )
}
