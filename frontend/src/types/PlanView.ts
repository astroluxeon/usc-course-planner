import type { RequirementType } from './enums'
import type { PlanCheckCourse } from './PlanCheck'

export interface PlanViewCourse extends PlanCheckCourse {
  requirementType: RequirementType | null
  requirementName?: string
  alternativeCourseIds?: string[]
}
