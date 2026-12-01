// Student scheduling preferences exposed by the backend (GET/PUT /api/preferences).

export type DayOfWeek = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY'

/** Times are "HH:mm" (24-hour), the value format of <input type="time">. */
export interface TimeRange {
  day: DayOfWeek
  start: string
  end: string
}

/** Body of PUT /api/preferences. A missing list means none; missing units mean the 12-18 default. */
export interface PreferencesInput {
  minUnits: number | null
  maxUnits: number | null
  daysOff: DayOfWeek[]
  unavailableTimes: TimeRange[]
  preferredStartTime: string | null
  preferredEndTime: string | null
  preferredCourses: string[]
  excludedCourses: string[]
}

export interface Preferences extends PreferencesInput {
  /** False until the student saves for the first time. */
  saved: boolean
  updatedAt: string | null
}

export const WEEKDAYS: DayOfWeek[] = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY']
export const ALL_DAYS: DayOfWeek[] = [...WEEKDAYS, 'SATURDAY', 'SUNDAY']

export const EMPTY_PREFERENCES: Preferences = {
  minUnits: null,
  maxUnits: null,
  daysOff: [],
  unavailableTimes: [],
  preferredStartTime: null,
  preferredEndTime: null,
  preferredCourses: [],
  excludedCourses: [],
  saved: false,
  updatedAt: null,
}
