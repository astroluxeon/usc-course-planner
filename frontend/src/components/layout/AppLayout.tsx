import { Outlet } from 'react-router'
import Header from './Header'
import Sidebar from './Sidebar'
import { useAuth } from '../../hooks/useAuth'
import LoadingIndicator from '../common/LoadingIndicator'

export default function AppLayout() {
  const { loading } = useAuth()
  return (
    <>
      <a className="skip-link" href="#main">Skip to content</a>
      <Header />
      <div className="app-shell">
        <Sidebar />
        <main id="main">{loading ? <LoadingIndicator label="Checking your session…" /> : <Outlet />}</main>
      </div>
    </>
  )
}
