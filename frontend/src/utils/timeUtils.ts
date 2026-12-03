// Helpers for "HH:mm" times and day names used by preferences and the schedule calendar.
import type { DayOfWeek } from '../types/Preferences'

/** "13:30" -> 810 */
export function toMinutes(time: string): number {
  const [h, m] = time.split(':').map(Number)
  return h * 60 + m
}

/** "13:30" -> "1:30 PM" */
export function formatTime(time: string): string {
  const [h, m] = time.split(':').map(Number)
  const suffix = h >= 12 ? 'PM' : 'AM'
  const hour = h % 12 === 0 ? 12 : h % 12
  return `${hour}:${String(m).padStart(2, '0')} ${suffix}`
}

export function formatRange(start: string, end: string): string {
  return `${formatTime(start)}–${formatTime(end)}`
}

/** "TUESDAY" -> "Tue" */
export function shortDay(day: DayOfWeek): string {
  return day.charAt(0) + day.slice(1, 3).toLowerCase()
}

/** "TUESDAY" -> "Tuesday" */
export function dayName(day: DayOfWeek): string {
  return titleCase(day)
}

export function titleCase(value: string): string {
  return value.charAt(0) + value.slice(1).toLowerCase()
}
