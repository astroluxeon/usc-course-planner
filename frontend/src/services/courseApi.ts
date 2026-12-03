import { getJson } from './apiClient'
import type { Term } from "../types/enums"
import type { CatalogSection } from "../types/Section"
import type { CourseDetail } from "../types/Course"
import type {
  CourseSearchFilters,
  CourseSearchResult,
} from '../types/Course'

export function searchCourses(
  filters: CourseSearchFilters = {},
  signal?: AbortSignal,
): Promise<CourseSearchResult[]> {
  const params = new URLSearchParams()

  if (filters.query?.trim()) {
    params.set('query', filters.query.trim())
  }

  if (filters.department?.trim()) {
    params.set('department', filters.department.trim())
  }

  if (filters.term) {
    params.set('term', filters.term)
  }

  const queryString = params.toString()
  const path = `/api/courses${queryString ? `?${queryString}` : ''}`

  return getJson<CourseSearchResult[]>(path, signal)
}
export function getCourse(courseCode: string, signal?: AbortSignal) {
  return getJson<CourseDetail>(`/api/courses/${encodeURIComponent(courseCode)}`, signal)
}

export function getCourseSections(courseCode: string, term: Term, year: number, signal?: AbortSignal) {
  const params = new URLSearchParams({ term, year: String(year) })
  return getJson<CatalogSection[]>(`/api/courses/${encodeURIComponent(courseCode)}/sections?${params}`, signal)
}
