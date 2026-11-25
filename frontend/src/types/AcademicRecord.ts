import type { Requirement } from './Requirement'

export interface AcademicRecord {
  id: string
  major: string
  minor?: string
  requirements: Requirement[]
}
