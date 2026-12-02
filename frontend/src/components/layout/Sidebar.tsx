import { NavLink } from 'react-router'

export default function Sidebar() {
  // Provides navigation between the main course planning screens.
  return (
    <nav aria-label="Main navigation">
      <NavLink to="/" end>Saved schedules</NavLink>
      <NavLink to="/stars">STARS upload</NavLink>
      <NavLink to="/preferences">Preferences</NavLink>
      <NavLink to="/courses">Course search</NavLink>
    </nav>
  )
}
