import { NavLink, useLocation } from 'react-router'
import Icon from '../common/Icon'

export default function Sidebar() {
  const { pathname, search } = useLocation()
  const catalog = new URLSearchParams(search).get('view') === 'courses'
  return (
    <aside className="sidebar">
      <nav aria-label="Main navigation">
        <NavLink to="/" end className={pathname.startsWith('/plans/') ? 'branch-active' : undefined}><Icon name="calendar" /> My schedules</NavLink>
        <NavLink to="/stars"><Icon name="file" /> STARS report</NavLink>
        <NavLink to="/preferences" end aria-current={pathname === '/preferences' && !catalog ? 'page' : false}><Icon name="sliders" /> Preferences</NavLink>
        <NavLink to="/preferences?view=courses" end aria-current={pathname === '/preferences' && catalog ? 'page' : false}><Icon name="search" /> Course search</NavLink>
      </nav>
    </aside>
  )
}
