import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import Icon from '../components/common/Icon'
import ErrorMessage from '../components/common/ErrorMessage'
import LoadingIndicator from '../components/common/LoadingIndicator'
import SavedPlanList from '../components/plans/SavedPlanList'
import { useAuth } from '../hooks/useAuth'
import { errorMessage } from '../services/apiClient'
import { getCurrentPlan, getPlans } from '../services/planApi'
import type { SavedPlan } from '../types/Plan'
import { termLabel } from '../utils/termUtils'

export default function HomePage() {
  const { user } = useAuth()
  const [plans, setPlans] = useState<SavedPlan[]>()
  const [current, setCurrent] = useState<SavedPlan>()
  const [error, setError] = useState('')

  useEffect(() => {
    if (!user) return
    const controller = new AbortController()
    Promise.all([getPlans(controller.signal), getCurrentPlan(controller.signal)])
      .then(([list, latest]) => {
        if (controller.signal.aborted) return
        setPlans(list)
        setCurrent(latest)
      })
      .catch(failure => { if (!controller.signal.aborted) setError(errorMessage(failure)) })
    return () => controller.abort()
  }, [user])

  return (
    <>
      <div className="page-heading">
        <div>
          <h1>My schedules</h1>
          <p>Plan your upcoming semesters around your degree requirements.</p>
        </div>
        {user && (
          <div className="actions">
            <Link className="button secondary" to="/plans/new">Build manually</Link>
            <Link className="button primary" to="/plans/generate">Generate schedules</Link>
          </div>
        )}
      </div>
      <ErrorMessage message={error} />
      {user && !plans && !error && <LoadingIndicator label="Loading your schedules…" />}
      {current && (
        <section className="panel section-heading">
          <div>
            <h2>Most recent schedule</h2>
            <p>{current.name} · {termLabel(current)} · {current.totalUnits} units</p>
          </div>
          <Link className="button primary" to={`/plans/${current.id}`}>Open schedule</Link>
        </section>
      )}
      {plans && plans.length > 0 && <SavedPlanList plans={plans} />}
      {(!user || plans?.length === 0) && (
        <section className="welcome panel">
          <div className="welcome-copy">
            <span className="tile-icon"><Icon name="calendar" size={23} /></span>
            <h2>Build your first schedule</h2>
            <p>{user ? 'Upload a STARS report for course recommendations, or choose sections from the catalog.' : 'Sign in to generate and save schedules, or browse the USC course catalog as a guest.'}</p>
            <div className="actions">
              <Link className="button primary" to={user ? '/stars' : '/login'}>{user ? 'Upload STARS report' : 'Sign in'}</Link>
              <Link className="button secondary" to="/courses">Search courses</Link>
            </div>
          </div>
          <div className="welcome-art" aria-hidden="true">
            <div className="art-grid">
              {Array.from({ length: 12 }, (_, index) => <span key={index} />)}
            </div>
          </div>
        </section>
      )}
    </>
  )
}
