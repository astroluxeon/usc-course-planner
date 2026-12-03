import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { getAcademicRecord } from '../../services/academicRecordApi'
import { errorMessage } from '../../services/apiClient'
import type { AcademicRecord } from '../../types/AcademicRecord'
import { requirementLabels } from '../../types/enums'
import ErrorMessage from '../common/ErrorMessage'

export default function DegreeProgress() {
  const [record, setRecord] = useState<AcademicRecord>()
  const [error, setError] = useState('')

  useEffect(() => {
    const controller = new AbortController()
    getAcademicRecord(controller.signal)
      .then(value => { if (!controller.signal.aborted) setRecord(value) })
      .catch(failure => { if (!controller.signal.aborted) setError(errorMessage(failure)) })
    return () => controller.abort()
  }, [])

  if (!record) return <ErrorMessage message={error} />

  return (
    <section className="panel form-stack">
      <h2>Remaining requirements used by the planner</h2>
      {record.requirements.length === 0 ? <p>No remaining requirements were found in your record.</p> : (
        <ul className="planner-list">
          {record.requirements.map(requirement => (
            <li key={requirement.id}>
              <strong>{requirement.description}</strong>
              <p className="muted">
                {[requirementLabels[requirement.type], requirement.tag,
                  requirement.coursesNeeded > 0 && `${requirement.coursesNeeded} courses needed`,
                  requirement.unitsNeeded > 0 && `${requirement.unitsNeeded} units needed`].filter(Boolean).join(' · ')}
              </p>
              {requirement.courseOptions.length > 0 && (
                <p className="actions">
                  {requirement.courseOptions.map(code => <Link key={code} to={`/courses/${encodeURIComponent(code)}`}>{code}</Link>)}
                </p>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
