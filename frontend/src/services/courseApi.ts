import type { Course } from '../types/Course'
import { request } from './apiClient'

export interface CourseFilters {
  query: string
  requirementType: string
  units: string
  day: string
  startTime: string
  endTime: string
}

export const defaultCourseFilters: CourseFilters = {
  query: '', requirementType: '', units: '', day: '', startTime: '', endTime: '',
}

export function searchCourses(filters: CourseFilters, signal: AbortSignal) {
  const params = new URLSearchParams()
  for (const [name, value] of Object.entries(filters)) {
    if (value.trim()) params.set(name, value.trim())
  }
  const query = params.toString()
  return request<Course[]>(query ? `/courses?${query}` : '/courses', { signal })
}
