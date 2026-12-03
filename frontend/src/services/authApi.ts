import type { User } from '../types/User'
import { ApiError, apiRequest, getJson } from './apiClient'

export async function getSession(signal: AbortSignal): Promise<User | null> {
  try {
    return await getJson<User>('/api/auth/me', signal)
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null
    throw error
  }
}

export function authenticate(mode: 'login' | 'register', email: string, password: string) {
  return apiRequest<User>('POST', `/api/auth/${mode}`, { email, password })
}

export function logout() {
  return apiRequest<void>('POST', '/api/auth/logout')
}
