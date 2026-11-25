import type { AcademicRecord } from '../../types/AcademicRecord'
import { requirementLabels } from '../../types/enums'
import Icon from '../common/Icon'

const statuses = [
  { label: 'Completed', className: 'complete', match: (status: string) => status === 'COMPLETED' || status === 'TRANSFERRED' },
  { label: 'In progress', className: 'progress', match: (status: string) => status === 'INPROGRESS' },
  { label: 'Remaining', className: 'remaining', match: (status: string) => status === 'REMAINING' },
]

export default function DegreeProgress({ record }: { record: AcademicRecord }) {
  const completed = record.requirements.filter(item => statuses[0].match(item.status)).length
  return (
    <section className="panel degree-panel" aria-labelledby="degree-heading">
      <div className="section-heading">
        <div><h2 id="degree-heading">Degree progress</h2><p className="muted">{record.major}{record.minor && ` · ${record.minor} minor`}</p></div>
        <span className="badge complete"><Icon name="check" size={15} /> {completed} of {record.requirements.length} completed</span>
      </div>
      {Object.entries(requirementLabels).map(([type, label]) => {
        const requirements = record.requirements.filter(item => item.type === type)
        if (!requirements.length) return null
        return (
          <details className="requirement-group" key={type} open>
            <summary>{label}<span className="muted">{requirements.length}</span></summary>
            <ul>
              {statuses.flatMap(status => requirements.filter(item => status.match(item.status)).map(item => (
                <li key={item.id}>
                  <div><strong>{item.name}</strong>{item.courseCodes?.length ? <div className="muted">{item.courseCodes.join(', ')}</div> : null}</div>
                  <span className={`badge ${status.className}`}>{item.status === 'TRANSFERRED' ? 'Transferred' : status.label}</span>
                </li>
              )))}
            </ul>
          </details>
        )
      })}
      {!record.requirements.length && <p className="muted">No requirements were returned for this report.</p>}
    </section>
  )
}
