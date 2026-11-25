import { useState } from 'react'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { useAuth } from '../../hooks/useAuth'
import { errorMessage } from '../../services/apiClient'
import ErrorMessage from '../common/ErrorMessage'

export default function LoginForm({ mode }: { mode: 'login' | 'register' }) {
  const register = mode === 'register'
  const { authenticate } = useAuth()
  const navigate = useNavigate()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    setBusy(true)
    setError('')
    try {
      await authenticate(mode, String(fields.get('username')).trim(), String(fields.get('password')))
      navigate('/', { replace: true })
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="form-stack" onSubmit={submit}>
      {error && <ErrorMessage message={error} />}
      <label>Username<input name="username" autoComplete="username" required pattern=".*\S.*" /></label>
      <label>Password<input type="password" name="password" autoComplete={register ? 'new-password' : 'current-password'} required /></label>
      <button className="button primary" disabled={busy}>{busy ? 'Please wait…' : register ? 'Create account' : 'Sign in'}</button>
    </form>
  )
}
