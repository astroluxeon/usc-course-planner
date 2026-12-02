import { getJson } from './apiClient'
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