// What the plan view shows for one term: each course with its chosen sections and the
// alternatives the student can swap in. A plan can hold just course and section ids (the plan
// generator's output); the page fills in names, units and times from the plan check response.
import type { RequirementType } from './enums'
import type { PlanCheckCourse } from './PlanCheck'

export interface PlanViewCourse extends PlanCheckCourse {
  requirementType: RequirementType | null
  /** e.g. "GE-A" or "Major core"; shown next to the tag. */
  requirementName?: string
  /** Courses that satisfy the same requirement (1-2 per the requirements doc). */
  alternatives: PlanViewCourse[]
}

export interface PlanView {
  planId: string
  title: string
  termLabel: string
  courses: PlanViewCourse[]
  /** True for the built-in sample plan, so the page can say so. */
  isSample?: boolean
}
