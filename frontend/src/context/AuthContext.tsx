import { createContext, useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import * as authApi from '../services/authApi'
import type { User } from '../types/User'

interface Auth {
  user: User | null
  loading: boolean
  authenticate: typeof authApi.authenticate
  logout: () => Promise<void>
}

export const AuthContext = createContext<Auth | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const controller = new AbortController()
    authApi.getSession(controller.signal)
      .then(session => { if (!controller.signal.aborted) setUser(session) })
      .catch(() => {})
      .finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [])

  return (
    <AuthContext.Provider value={{
      user, loading,
      async authenticate(mode, username, password) {
        const session = await authApi.authenticate(mode, username, password)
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
