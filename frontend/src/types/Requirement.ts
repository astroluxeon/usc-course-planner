import type { RequirementType, CourseStatus } from './enums'

export interface Requirement {
  id: string
  name: string
  type: RequirementType | 'PRE_MAJOR'
  status: CourseStatus | 'REMAINING'
  courseCodes?: string[]
}
