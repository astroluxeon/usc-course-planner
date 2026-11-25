import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import StarsReportUpload from '../components/academic-record/StarsReportUpload'
import DegreeProgress from '../components/academic-record/DegreeProgress'
import ErrorMessage from '../components/common/ErrorMessage'
import LoadingIndicator from '../components/common/LoadingIndicator'
import { getAcademicRecord, uploadStarsReport } from '../services/academicRecordApi'
import { errorMessage } from '../services/apiClient'
import { useAuth } from '../hooks/useAuth'
import { usePlanner } from '../context/PlannerContext'
import { sampleRecord } from '../data/sample'

export default function StarsReportPage() {
  const { user } = useAuth()
  const { data, update } = usePlanner()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(Boolean(user && !data.record))
  const upload = useRef<AbortController | null>(null)

  useEffect(() => {
    if (!user || data.record) return
    const controller = new AbortController()
    getAcademicRecord(controller.signal)
      .then(record => { if (record && !controller.signal.aborted) update({ record, sample: false }) })
      .catch(failure => { if (!controller.signal.aborted) setError(errorMessage(failure)) })
      .finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [user, data.record, update])

  useEffect(() => () => upload.current?.abort(), [])

  async function parse(file: File) {
    const controller = new AbortController()
    upload.current = controller
    setBusy(true)
    setError('')
    try {
      const record = await uploadStarsReport(file, controller.signal)
      if (!controller.signal.aborted) update({ record, sample: false })
    } catch (failure) {
      if (!controller.signal.aborted) setError(errorMessage(failure))
    } finally {
      if (!controller.signal.aborted) setBusy(false)
    }
  }

  const record = data.record ?? (data.sample ? sampleRecord : null)

  return (
    <>
      <div className="page-heading">
        <h1>STARS report</h1>
        <p>Import your academic record to see your progress and plan what comes next.</p>
      </div>
      {error && <ErrorMessage message={error} />}
      <div className="content-grid">
        <section className="panel">
          <h2>Upload your report</h2>
          <p className="muted panel-intro">Download your STARS report as a PDF from myUSC, then add it below.</p>
          {loading && !data.record ? <LoadingIndicator label="Loading your academic record…" /> : <StarsReportUpload onUpload={parse} busy={busy} />}
          {record && <Link className="button secondary next-action" to="/preferences">Set preferences</Link>}
          {!user && !data.record && !data.sample && (
            <button className="text-button next-action" disabled={busy} onClick={() => { setError(''); update({ sample: true }) }}>Try a sample record</button>
          )}
        </section>
        {record ? <DegreeProgress record={record} /> : (
          <section className="panel companion">
            <h2>What you’ll see</h2>
            <ul className="check-list">
              <li>Completed and transferred coursework</li>
              <li>Courses you’re currently taking</li>
              <li>Remaining GE, pre-major, major, and minor requirements</li>
            </ul>
          </section>
        )}
      </div>
      {data.sample && !data.record && <p className="notice">You’re viewing an example academic record.</p>}
    </>
  )
}
