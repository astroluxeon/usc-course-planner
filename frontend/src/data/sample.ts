import type { AcademicRecord } from '../types/AcademicRecord'
import type { Course } from '../types/Course'
import type { MeetingTime, Weekday } from '../types/MeetingTime'
import type { Plan } from '../types/Plan'
import type { Preferences } from '../types/Preferences'
import type { CourseFilters } from '../services/courseApi'
import { overlaps } from '../utils/planUtils'
import { semesterUnits, upcomingTerms } from '../utils/termUtils'

const meeting = (day: Weekday, startTime: string, endTime: string): MeetingTime => ({ day, startTime, endTime })

export const sampleCourses: Course[] = [
  { id: 'sample-cs101', code: 'CS 101', name: 'Introduction to Programming', description: 'Solve problems with code while learning functions, loops, and basic data structures.', units: 4, department: 'Computing', requirementType: 'MAJOR', meetingTimes: [meeting('Monday', '10:00', '11:50')] },
  { id: 'sample-cs201', code: 'CS 201', name: 'Data Structures', description: 'Implement lists, trees, and graphs and analyze the performance of algorithms.', units: 4, department: 'Computing', requirementType: 'MAJOR', prerequisites: ['CS 101'], meetingTimes: [meeting('Wednesday', '10:00', '11:50')] },
  { id: 'sample-math120', code: 'MATH 120', name: 'Discrete Mathematics', description: 'Explore logic, proofs, counting, and graph theory through applications in computing.', units: 4, department: 'Mathematics', requirementType: 'MAJOR', meetingTimes: [meeting('Tuesday', '09:00', '10:50')] },
  { id: 'sample-art105', code: 'ART 105', name: 'Visual Culture', description: 'Study how images, objects, and spaces shape everyday life and public culture.', units: 4, department: 'Arts', requirementType: 'GE', meetingTimes: [meeting('Thursday', '13:00', '14:50')] },
  { id: 'sample-film110', code: 'FILM 110', name: 'Introduction to Film', description: 'Read films closely and learn how editing, sound, and cinematography tell stories.', units: 4, department: 'Cinema', requirementType: 'GE', meetingTimes: [meeting('Tuesday', '15:00', '16:50')] },
  { id: 'sample-design210', code: 'DES 210', name: 'Interaction Design Studio', description: 'Prototype interfaces for a small software project and test them with prospective users.', units: 2, department: 'Design', requirementType: 'MINOR', meetingTimes: [meeting('Friday', '13:00', '14:50')] },
  { id: 'sample-writ220', code: 'WRIT 220', name: 'Writing for Public Audiences', description: 'Write and revise essays about technical and cultural topics for general readers.', units: 4, department: 'Writing', requirementType: 'ELECTIVE', meetingTimes: [meeting('Wednesday', '10:00', '11:50')] },
]

export const sampleRecord: AcademicRecord = {
  id: 'sample-record',
  major: 'Computing',
  minor: 'Design',
  requirements: [
    { id: 'ge1', name: 'Communication', type: 'GE', status: 'COMPLETED' },
    { id: 'ge2', name: 'Arts and culture', type: 'GE', status: 'REMAINING', courseCodes: ['ART 105', 'FILM 110'] },
    { id: 'pre1', name: 'Quantitative foundations', type: 'PRE_MAJOR', status: 'TRANSFERRED' },
    { id: 'major1', name: 'Foundations seminar', type: 'MAJOR', status: 'INPROGRESS' },
    { id: 'major2', name: 'Computing core', type: 'MAJOR', status: 'REMAINING', courseCodes: ['CS 101', 'CS 201', 'MATH 120'] },
    { id: 'minor1', name: 'Design studio', type: 'MINOR', status: 'REMAINING', courseCodes: ['DES 210'] },
  ],
}

export function searchSampleCourses(filters: CourseFilters) {
  const words = filters.query.trim().toLowerCase().split(/\s+/)
  return sampleCourses.filter(course => {
    const text = `${course.code} ${course.name} ${course.description} ${course.department}`.toLowerCase()
    return words.every(word => text.includes(word))
      && (!filters.requirementType || course.requirementType === filters.requirementType)
      && (!filters.units || course.units === Number(filters.units))
      && (!(filters.day || filters.startTime || filters.endTime) || course.meetingTimes?.some(time =>
        (!filters.day || time.day === filters.day)
        && (!filters.startTime || time.startTime >= filters.startTime)
        && (!filters.endTime || time.endTime <= filters.endTime)))
  })
}

export function createSamplePlan(preferences: Preferences): Plan {
  const semesters = upcomingTerms().slice(0, 4)
  const chosen = new Set<string>()
  const ge = sampleCourses.filter(course => course.requirementType === 'GE' && !preferences.excludedCourses.includes(course.code))
  const preferred = (course: Course) => Number(preferences.preferredCourses.includes(course.code))
  ge.sort((a, b) => preferred(b) - preferred(a))
  const courses = sampleCourses.filter(course =>
    !preferences.excludedCourses.includes(course.code)
    && (course.requirementType !== 'GE' || course === ge[0]))

  for (const course of courses) {
    if (course.prerequisites?.some(code => !chosen.has(code))) {
      throw new Error(`No sample plan fits these preferences. Include the prerequisites for ${course.code}, or exclude the course.`)
    }
    const eligible = semesters.filter(semester =>
      semesterUnits(semester) + course.units <= preferences.maxUnits
      && (course.prerequisites ?? []).every(code =>
        semesters.slice(0, semesters.indexOf(semester)).some(previous => previous.courses.some(entry => entry.course.code === code))))
    if (!eligible.length) throw new Error('No sample plan fits. Try increasing your unit limit or excluding a course.')
    const allowed = !course.meetingTimes?.some(time => preferences.unavailableTimes.some(block => overlaps(time, block)))
    const available = eligible.find(semester => !course.meetingTimes?.some(time =>
      semester.courses.some(entry => entry.course.meetingTimes?.some(other => overlaps(time, other)))))
    const semester = available ?? eligible[0]
    semester.courses.push({
      course,
      warnings: allowed && available ? [] : ['Potential time conflict'],
      alternatives: course === ge[0] ? ge.slice(1, 3) : [],
    })
    chosen.add(course.code)
  }
  if (!chosen.size) throw new Error('No sample courses match. Try removing an excluded course.')
  return { id: 'sample-plan', name: 'Sample course plan', semesters, sample: true }
}
