import type { Term } from './enums'
import type { CatalogSection } from './Section'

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
export interface CourseDetail extends Omit<CourseSearchResult, 'offeredTerms'> {
  prerequisiteCourseIds: string[]
  tags: string[]
  sections: CatalogSection[]
}
