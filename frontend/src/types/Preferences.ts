import type { MeetingTime } from './MeetingTime'

export interface Preferences {
  maxUnits: number
  unavailableTimes: MeetingTime[]
  preferredCourses: string[]
  excludedCourses: string[]
}

export const defaultPreferences: Preferences = {
  maxUnits: 16,
  unavailableTimes: [],
  preferredCourses: [],
  excludedCourses: [],
}
