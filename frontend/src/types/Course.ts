export type Term = 'FALL' | 'SPRING' | 'SUMMER'

export interface CourseSearchResult {
  courseID: string
  courseName: string
  department: string
  units: number
  description: string | null
  offeredTerms: Term[]
}

export interface CourseSearchFilters {
  query?: string
  department?: string
  term?: Term
}