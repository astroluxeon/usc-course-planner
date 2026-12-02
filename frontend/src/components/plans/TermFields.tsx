import { useId } from 'react'
import type { Term } from '../../types/enums'
import { seasonLabel, terms } from '../../utils/termUtils'

export default function TermFields({ term, year, onTerm, onYear }: {
  term: Term
  year: string
  onTerm: (value: Term) => void
  onYear: (value: string) => void
}) {
  const termId = useId()
  return (
    <>
      <div className="planner-field">
        <label htmlFor={termId}>Term</label>
        <select id={termId} value={term} onChange={event => onTerm(event.target.value as Term)}>
          {terms.map(value => <option key={value} value={value}>{seasonLabel(value)}</option>)}
        </select>
      </div>
      <label>
        Year
        <input type="number" min={1900} max={2200} required value={year} onChange={event => onYear(event.target.value)} />
      </label>
    </>
  )
}
