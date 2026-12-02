import { Link, Navigate, useLocation } from 'react-router'
import LoginForm from '../components/auth/LoginForm'
import Icon from '../components/common/Icon'
import { useAuth } from '../hooks/useAuth'

export default function LoginPage() {
  const { pathname, state } = useLocation()
  const { user } = useAuth()
  const register = pathname === '/register'
  const returnTo = typeof state?.returnTo === 'string' && /^\/(stars|courses|plans|preferences)(?:$|[/?#])/.test(state.returnTo)
    ? state.returnTo
    : '/'
  if (user) return <Navigate to={returnTo} replace />
  return (
    <section className="panel auth-panel">
      <span className="tile-icon"><Icon name="user" size={23} /></span>
      <h1>{register ? 'Create an account' : 'Sign in'}</h1>
      <p className="muted">Sign in to keep your schedule for your next visit.</p>
      <LoginForm key={pathname} mode={register ? 'register' : 'login'} />
      <Link className="button secondary" to="/">Continue as Guest</Link>
      <p className="auth-switch">
        {register ? 'Already have an account?' : 'New to Course Planner?'}{' '}
        <Link to={register ? '/login' : '/register'} state={state}>{register ? 'Sign in' : 'Create an account'}</Link>
      </p>
    </section>
  )
}
