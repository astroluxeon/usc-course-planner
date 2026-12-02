import { createContext } from 'react'
import type { authenticate } from '../services/authApi'
import type { User } from '../types/User'

interface Auth {
  user: User | null
  loading: boolean
  sessionError: string
  authenticate: typeof authenticate
  logout: () => Promise<void>
}

export const AuthContext = createContext<Auth | null>(null)
