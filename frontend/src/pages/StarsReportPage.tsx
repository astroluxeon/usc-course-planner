import { useState } from 'react'
import { Link } from 'react-router'
import StarsReportUpload from '../components/academic-record/StarsReportUpload'
import DegreeProgress from '../components/academic-record/DegreeProgress'
import { useAuth } from '../hooks/useAuth'

export default function StarsReportPage() {
  const { user } = useAuth()
  const [revision, setRevision] = useState(0)

  return (
    <>
      <div className="page-heading">
        <div>
          <h1>STARS report</h1>
          <p>Import your academic record to see your degree progress.</p>
        </div>
        {user && <Link className="button primary" to="/plans/generate">Generate a schedule</Link>}
      </div>
      {user ? (
        <>
          <div className="panel"><StarsReportUpload onSaved={() => setRevision(value => value + 1)} /></div>
          <DegreeProgress key={revision} />
        </>
      ) : (
        <section className="panel form-stack">
          <p>Sign in to upload a STARS PDF and keep your academic record.</p>
          <Link className="button primary" to="/login" state={{ returnTo: '/stars' }}>Sign in</Link>
        </section>
      )}
    </>
  )
}
