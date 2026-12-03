import { useEffect, useState } from 'react'
import { errorMessage } from '../services/apiClient'
import { getPreferences } from '../services/preferencesApi'
import type { Preferences } from '../types/Preferences'

export function useSchedulePreferences() {
  const [preferences, setPreferences] = useState<Preferences>()
  const [preferencesError, setPreferencesError] = useState('')

  useEffect(() => {
    const controller = new AbortController()
    getPreferences(controller.signal)
      .then(value => { if (!controller.signal.aborted) setPreferences(value) })
      .catch(failure => { if (!controller.signal.aborted) setPreferencesError(errorMessage(failure)) })
    return () => controller.abort()
  }, [])

  return { preferences, preferencesError }
}
