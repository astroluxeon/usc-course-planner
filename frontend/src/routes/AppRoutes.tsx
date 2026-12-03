import { Link, Outlet, Route, Routes, useLocation } from 'react-router'
import AppLayout from '../components/layout/AppLayout'
import LoginPage from '../pages/LoginPage'
import HomePage from '../pages/HomePage'
import StarsReportPage from '../pages/StarsReportPage'
import PreferencesPage from '../pages/PreferencesPage'
import SchedulePage from '../pages/SchedulePage'
import NotFoundPage from '../pages/NotFoundPage'
import CourseSearchPage from '../pages/CourseSearchPage'
import CourseDetailPage from '../pages/CourseDetailPage'
import GenerateSchedulePage from '../pages/GenerateSchedulePage'
import { useAuth } from '../hooks/useAuth'

function ScheduleAccess() {
  const { user } = useAuth()
  const { pathname, search } = useLocation()
  return user ? <Outlet /> : (
    <section className="panel form-stack">
      <h1>Schedules</h1>
      <p>Sign in to generate, check, and save schedules.</p>
      <Link className="button primary" to="/login" state={{ returnTo: pathname + search }}>Sign in</Link>
    </section>
  )
}

export default function AppRoutes() {
  return (
    <Routes>
      <Route element={<AppLayout />}>
        <Route index element={<HomePage />} />
        <Route path="login" element={<LoginPage />} />
        <Route path="register" element={<LoginPage />} />
        <Route path="stars" element={<StarsReportPage />} />
        <Route path="preferences" element={<PreferencesPage />} />
        <Route element={<ScheduleAccess />}>
          <Route path="plans/new" element={<SchedulePage />} />
          <Route path="plans/generate" element={<GenerateSchedulePage />} />
          <Route path="plans/:planId" element={<SchedulePage />} />
        </Route>
        <Route path="*" element={<NotFoundPage />} />
        <Route path="courses" element={<CourseSearchPage />} />
        <Route path="courses/:courseCode" element={<CourseDetailPage />} />
      </Route>
    </Routes>
  )
}
