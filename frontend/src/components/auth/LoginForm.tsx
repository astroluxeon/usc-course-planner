import { useState } from 'react'
import type { FormEvent } from 'react'
import { useAuth } from '../../hooks/useAuth'
import { errorMessage } from '../../services/apiClient'
import ErrorMessage from '../common/ErrorMessage'

export default function LoginForm({ mode }: { mode: 'login' | 'register' }) {
  const register = mode === 'register'
  const { authenticate } = useAuth()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    setBusy(true)
    setError('')
    try {
      await authenticate(mode, String(fields.get('email')).trim(), String(fields.get('password')))
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="form-stack" onSubmit={submit}>
      {error && <ErrorMessage message={error} />}
      <label>Email<input type="email" name="email" autoComplete="username" maxLength={254} required /></label>
      <label>Password<input type="password" name="password" autoComplete={register ? 'new-password' : 'current-password'} minLength={register ? 8 : undefined} maxLength={register ? 72 : undefined} required /></label>
      <button className="button primary" disabled={busy}>{busy ? 'Please wait…' : register ? 'Create account' : 'Sign in'}</button>
    </form>
  )
}
