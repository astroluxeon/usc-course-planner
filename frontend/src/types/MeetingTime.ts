export const weekdays = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'] as const
export type Weekday = typeof weekdays[number]

export interface MeetingTime {
  day: Weekday
  startTime: string
  endTime: string
}
