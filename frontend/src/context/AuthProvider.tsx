import { useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { errorMessage } from '../services/apiClient'
import * as authApi from '../services/authApi'
import type { User } from '../types/User'

import { AuthContext } from './AuthContext'

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [sessionError, setSessionError] = useState('')
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const controller = new AbortController()
    authApi.getSession(controller.signal)
      .then(session => { if (!controller.signal.aborted) setUser(session) })
      .catch(error => { if (!controller.signal.aborted) setSessionError(errorMessage(error)) })
      .finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [])

  return (
    <AuthContext.Provider value={{
      user, loading, sessionError,
      async authenticate(mode, email, password) {
        const session = await authApi.authenticate(mode, email, password)
        setSessionError('')
        setUser(session)
        return session
      },
      async logout() {
        await authApi.logout()
        setUser(null)
      },
    }}>
      {children}
    </AuthContext.Provider>
  )
}
