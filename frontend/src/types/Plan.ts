import type { Course } from './Course'
import type { Term } from './enums'

export interface PlannedCourse {
  course: Course
  warnings?: string[]
  alternatives?: Course[]
}

export interface Semester {
  term: Term
  year: number
  courses: PlannedCourse[]
}

export interface Plan {
  id: string
  name: string
  semesters: Semester[]
  sample?: boolean
}
