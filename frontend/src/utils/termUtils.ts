import type { Semester } from '../types/Plan'

export function termLabel({ term, year }: Semester) {
  return `${term[0]}${term.slice(1).toLowerCase()} ${year}`
}

export function upcomingTerms(now = new Date()): Semester[] {
  const year = now.getFullYear()
  const firstFall = now.getMonth() < 7
  return Array.from({ length: 8 }, (_, index) => {
    const offset = index + (firstFall ? 0 : 1)
    return {
      term: offset % 2 === 0 ? 'FALL' : 'SPRING',
      year: year + Math.ceil(offset / 2),
      courses: [],
    }
  })
}

export const semesterUnits = (semester: Semester) =>
  semester.courses.reduce((sum, entry) => sum + entry.course.units, 0)
