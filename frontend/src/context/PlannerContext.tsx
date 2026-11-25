import { createContext, useCallback, useContext, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import type { AcademicRecord } from '../types/AcademicRecord'
import type { Plan } from '../types/Plan'
import { defaultPreferences } from '../types/Preferences'
import type { Preferences } from '../types/Preferences'
import { useAuth } from '../hooks/useAuth'

interface PlannerData {
  record: AcademicRecord | null
  preferences: Preferences
  plan: Plan | null
  sample: boolean
}

const empty: PlannerData = { record: null, preferences: defaultPreferences, plan: null, sample: false }
const guestKey = 'usc-course-planner:guest'
const PlannerContext = createContext<{
  data: PlannerData
  update: (patch: Partial<PlannerData>) => void
} | null>(null)

function readGuestData(): PlannerData {
  try {
    const stored = sessionStorage.getItem(guestKey)
    return stored ? { ...empty, ...JSON.parse(stored) } : empty
  } catch {
    return empty
  }
}

function PlannerSession({ guest, children }: { guest: boolean; children: ReactNode }) {
  const [data, setData] = useState(() => guest ? readGuestData() : empty)

  const current = useRef(data)

  const update = useCallback((patch: Partial<PlannerData>) => {
    const next = { ...current.current, ...patch }
    current.current = next
    setData(next)
    if (guest) {
      try {
        sessionStorage.setItem(guestKey, JSON.stringify({ ...next, record: null }))
      } catch {
        // Browser storage can be unavailable. Keep the current tab usable in memory.
      }
    }
  }, [guest])

  return <PlannerContext.Provider value={{ data, update }}>{children}</PlannerContext.Provider>
}

export function PlannerProvider({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  return <PlannerSession key={user ? `account:${user.id}` : 'guest'} guest={!user}>{children}</PlannerSession>
}

export function usePlanner() {
  const planner = useContext(PlannerContext)
  if (!planner) throw new Error('PlannerProvider is required.')
  return planner
}
