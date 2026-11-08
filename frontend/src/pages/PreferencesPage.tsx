import PreferencesForm from '../components/preferences/PreferencesForm'
import CourseSearch from '../components/courses/CourseSearch'
import CourseList from '../components/courses/CourseList'

export default function PreferencesPage() {
  // Provides scheduling preferences and course search on one screen.
  return (
    <>
      <h1>Preferences and course search</h1>
      <PreferencesForm />
      <CourseSearch />
      <CourseList />
    </>
  )
}
