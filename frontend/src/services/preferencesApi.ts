import type { Preferences } from '../types/Preferences'
import { getOptional, request } from './apiClient'

export const getPreferences = (signal: AbortSignal) => getOptional<Preferences>('/preferences', signal)
export const savePreferences = (preferences: Preferences) =>
  request<void>('/preferences', { method: 'PUT', body: JSON.stringify(preferences) })
