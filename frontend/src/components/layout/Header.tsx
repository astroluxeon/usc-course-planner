import { Link } from 'react-router'

export default function Header() {
  // Displays the application name and an entry point for signing in.
  return (
    <header>
      <Link to="/">USC Course Planner</Link>
      <Link to="/login">Log in</Link>
    </header>
  )
}
