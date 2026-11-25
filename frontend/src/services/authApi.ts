import type { User } from '../types/User'
import { request } from './apiClient'

export function getSession(signal: AbortSignal) {
  return request<User | null>('/auth/session', { signal })
}

export function authenticate(mode: 'login' | 'register', username: string, password: string) {
  return request<User>(`/auth/${mode}`, {
    method: 'POST',
    body: JSON.stringify({ username, password }),
  })
}

export function logout() {
  return request<void>('/auth/logout', { method: 'POST' })
}
