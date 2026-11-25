import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import Icon from '../components/common/Icon'
import ErrorMessage from '../components/common/ErrorMessage'
import LoadingIndicator from '../components/common/LoadingIndicator'
import ScheduleCalendar from '../components/plans/ScheduleCalendar'
import { usePlanner } from '../context/PlannerContext'
import { useAuth } from '../hooks/useAuth'
import { errorMessage } from '../services/apiClient'
import { getCurrentPlan } from '../services/planApi'

export default function HomePage() {
  const { user } = useAuth()
  const { data, update } = usePlanner()
  const [loading, setLoading] = useState(Boolean(user && !data.plan))
  const [error, setError] = useState('')
  const plan = data.plan

  useEffect(() => {
    if (!user || plan) return
    const controller = new AbortController()
    getCurrentPlan(controller.signal)
      .then(result => { if (result && !controller.signal.aborted) update({ plan: result }) })
      .catch(failure => { if (!controller.signal.aborted) setError(errorMessage(failure)) })
      .finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [user, plan, update])

  return (
    <>
      <div className="page-heading">
        <h1>My schedules</h1>
        <p>Plan your upcoming semesters around your degree requirements.</p>
      </div>
      {error && <ErrorMessage message={error} />}
      {loading && !plan ? <LoadingIndicator label="Loading your schedule…" /> : plan ? (
        <section className="panel">
          <div className="section-heading">
            <div><h2><Link className="heading-link" to={`/plans/${encodeURIComponent(plan.id)}`}>{plan.name}</Link></h2>
              <p className="muted">{plan.sample ? 'Sample data' : user ? 'Current plan' : 'Guest plan · this tab only'}</p></div>
            <div className="actions">
              <Link className="button secondary small" to="/preferences?view=courses">Search courses</Link>
              <Link className="button secondary small" to="/preferences">Preferences</Link>
              <Link className="button primary small" to="/stars">Reschedule</Link>
            </div>
          </div>
          <ScheduleCalendar plan={plan} />
        </section>
      ) : (
        <section className="welcome panel">
          <div className="welcome-copy">
            <span className="tile-icon"><Icon name="calendar" size={23} /></span>
            <h2>Build your first schedule</h2>
            <p>Start with your STARS report for course recommendations, or browse the catalog to build a plan by hand.</p>
            <div className="actions">
              <Link className="button primary" to="/stars"><Icon name="plus" size={18} /> New schedule</Link>
              <Link className="button secondary" to="/preferences?view=courses"><Icon name="search" size={18} /> Search courses</Link>
            </div>
          </div>
          <div className="welcome-art" aria-hidden="true">
            <div className="art-grid">
              <span /><span /><span /><span /><span /><span /><span /><span /><span /><span /><span /><span />
            </div>
          </div>
        </section>
      )}
    </>
  )
}
