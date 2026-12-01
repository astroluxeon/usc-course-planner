// Backend requests for reading and saving scheduling preferences.
// Guests can't call the API, so their preferences live in sessionStorage and are gone when
// the tab closes, as the requirements describe for guest mode.

import type { Preferences, PreferencesInput } from '../types/Preferences'
import { EMPTY_PREFERENCES } from '../types/Preferences'
import { ApiError, apiRequest } from './apiClient'

const GUEST_KEY = 'guestPreferences'

export function getPreferences(): Promise<Preferences> {
  return apiRequest<Preferences>('GET', '/api/preferences')
}

/** Replaces all saved preferences; the response holds the cleaned-up values (sorted, merged). */
export function savePreferences(input: PreferencesInput): Promise<Preferences> {
  return apiRequest<Preferences>('PUT', '/api/preferences', input)
}

export function resetPreferences(): Promise<void> {
  return apiRequest<void>('DELETE', '/api/preferences')
}

export function isNotSignedIn(error: unknown): boolean {
  return error instanceof ApiError && error.status === 401
}

export function loadGuestPreferences(): Preferences {
  try {
    const raw = sessionStorage.getItem(GUEST_KEY)
    return raw ? { ...EMPTY_PREFERENCES, ...JSON.parse(raw) } : EMPTY_PREFERENCES
  } catch {
    return EMPTY_PREFERENCES
  }
}

export function saveGuestPreferences(input: PreferencesInput): Preferences {
  const saved: Preferences = { ...input, saved: true, updatedAt: new Date().toISOString() }
  try {
    sessionStorage.setItem(GUEST_KEY, JSON.stringify(saved))
  } catch {
    // Storage can be unavailable (private mode); the values still apply until the page reloads.
  }
  return saved
}

export function clearGuestPreferences(): void {
  try {
    sessionStorage.removeItem(GUEST_KEY)
  } catch {
    // Nothing to clear.
  }
}
