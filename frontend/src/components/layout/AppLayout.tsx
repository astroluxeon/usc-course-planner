import { Outlet } from 'react-router'
import Header from './Header'
import Sidebar from './Sidebar'
import { useAuth } from '../../hooks/useAuth'
import ErrorMessage from '../common/ErrorMessage'
import LoadingIndicator from '../common/LoadingIndicator'

export default function AppLayout() {
  const { user, loading, sessionError } = useAuth()
  return (
    <>
      <a className="skip-link" href="#main">Skip to content</a>
      <Header />
      <div className="app-shell">
        <aside className="sidebar"><Sidebar /></aside>
        <main id="main">
          <ErrorMessage message={sessionError} />
          {loading ? <LoadingIndicator label="Checking your session…" /> : <Outlet key={user?.id ?? 'guest'} />}
        </main>
      </div>
    </>
  )
}
