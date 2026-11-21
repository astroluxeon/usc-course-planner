import { Route, Routes } from 'react-router'
import AppLayout from '../components/layout/AppLayout'
import LoginPage from '../pages/LoginPage'
import RegisterPage from '../pages/RegisterPage'
import HomePage from '../pages/HomePage'
import StarsReportPage from '../pages/StarsReportPage'
import PreferencesPage from '../pages/PreferencesPage'
import SchedulePage from '../pages/SchedulePage'
import NotFoundPage from '../pages/NotFoundPage'
import CourseSearchPage from '../pages/CourseSearchPage'

export default function AppRoutes() {
  // Connects each planned screen to a URL; authentication guards will be added later.
  return (
    <Routes>
      <Route element={<AppLayout />}>
        <Route index element={<HomePage />} />
        <Route path="login" element={<LoginPage />} />
        <Route path="register" element={<RegisterPage />} />
        <Route path="stars" element={<StarsReportPage />} />
        <Route path="preferences" element={<PreferencesPage />} />
        <Route path="plans/:planId" element={<SchedulePage />} />
        <Route path="*" element={<NotFoundPage />} />
        <Route path="courses" element={<CourseSearchPage />} />
      </Route>
    </Routes>
  )
}
