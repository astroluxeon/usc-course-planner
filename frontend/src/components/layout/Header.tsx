import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useAuth } from '../../hooks/useAuth'
import { errorMessage } from '../../services/apiClient'
import ErrorMessage from '../common/ErrorMessage'
import Icon from '../common/Icon'

export default function Header() {
  const { user, loading, logout } = useAuth()
  const navigate = useNavigate()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function signOut() {
    setBusy(true)
    setError('')
    try {
      await logout()
      navigate('/')
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <header className="site-header">
        <div className="header-inner">
          <Link className="brand" to="/">
            <span className="brand-mark"><Icon name="mark" size={25} /></span>
            <span><strong>USC</strong> Course Planner</span>
          </Link>
          {!loading && (
            <div className="account">
              {user ? (
                <><span className="account-name">{user.username}</span><button className="button secondary small" onClick={signOut} disabled={busy}>Sign out</button></>
              ) : (
                <><span className="account-name">Guest mode</span><Link className="button secondary small" to="/login"><Icon name="user" size={17} /> Sign in</Link></>
              )}
            </div>
          )}
        </div>
      </header>
      {error && <div className="site-notice"><ErrorMessage message={error} /></div>}
    </>
  )
}
