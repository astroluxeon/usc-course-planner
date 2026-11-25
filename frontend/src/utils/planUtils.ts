import type { AcademicRecord } from '../types/AcademicRecord'
import type { Course } from '../types/Course'
import type { Plan } from '../types/Plan'
import type { Preferences } from '../types/Preferences'
import type { MeetingTime } from '../types/MeetingTime'
import { semesterUnits, upcomingTerms } from './termUtils'

export function overlaps(first: MeetingTime, second: MeetingTime) {
  return first.day === second.day && first.startTime < second.endTime && second.startTime < first.endTime
}

export function addCourse(plan: Plan | null, course: Course, index: number, preferences: Preferences, record: AcademicRecord | null, sample: boolean): Plan {
  if (plan && Boolean(plan.sample) !== sample) {
    throw new Error('The current plan uses a different catalog. Open the matching catalog to edit it.')
  }
  const draft = plan ?? {
    id: sample ? 'sample-manual' : 'guest-plan',
    name: sample ? 'Sample manual plan' : 'My course plan',
    semesters: upcomingTerms(),
    sample,
  }
  const semester = draft.semesters[index]
  if (!semester) throw new Error('Choose a semester.')
  if (draft.semesters.some(term => term.courses.some(entry => entry.course.id === course.id))) {
    throw new Error(`${course.code} is already in this plan.`)
  }

  const warnings: string[] = []
  if (semesterUnits(semester) + course.units > preferences.maxUnits) warnings.push('Above your semester unit limit')
  if (preferences.excludedCourses.includes(course.code)) warnings.push('Course is on your avoid list')
  const completed = record?.requirements
    .filter(item => item.status === 'COMPLETED' || item.status === 'TRANSFERRED')
    .flatMap(item => item.courseCodes ?? []) ?? []
  const prior = draft.semesters.slice(0, index).flatMap(term => term.courses.map(entry => entry.course.code))
  const missing = course.prerequisites?.filter(code => !completed.includes(code) && !prior.includes(code)) ?? []
  if (missing.length) warnings.push(`Unmet prerequisites: ${missing.join(', ')}`)
  const blocked = [
    ...preferences.unavailableTimes,
    ...semester.courses.flatMap(entry => entry.course.meetingTimes ?? []),
  ]
  if (course.meetingTimes?.some(time => blocked.some(other => overlaps(time, other)))) warnings.push('Potential time conflict')
  return {
    ...draft,
    semesters: draft.semesters.map((term, position) => position === index
      ? { ...term, courses: [...term.courses, { course, warnings }] }
      : term),
  }
}
