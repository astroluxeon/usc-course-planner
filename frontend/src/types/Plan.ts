// Mirrors backend planner records.
import type { RequirementType, Term } from './enums'
import type { CatalogSection } from './Section'
import type { PlanCheckResponse } from './PlanCheck'

export interface PlannedCourse {
  courseId: string
  name: string
  units: number
  requirementId: string | null
  requirementName: string | null
  requirementType: RequirementType | null
  addedAsPrerequisite: boolean
  sectionIds: string[]
  alternativeCourseIds: string[]
}

export interface PlannedTerm {
  termCode: number // USC format: 20271 = Spring 2027, 20273 = Fall 2027
  term: Term
  year: number
  courses: PlannedCourse[]
  totalUnits: number
}

export type PlanWarningKind =
  | 'UNKNOWN_COURSE'
  | 'REQUIREMENT_UNSATISFIABLE'
  | 'PREREQUISITE_NOT_IN_CATALOG'
  | 'PREREQUISITE_CYCLE'
  | 'BELOW_MIN_UNITS'
  | 'NOT_SCHEDULED'
  | 'PREFERENCES_RELAXED'
  | 'SECTION_DATA_UNAVAILABLE'
  | 'NO_CONFLICT_FREE_SECTIONS'

export interface PlanWarning {
  kind: PlanWarningKind
  courseId: string | null
  requirementId: string | null
  message: string
}

export interface GeneratedPlan {
  terms: PlannedTerm[]
  warnings: PlanWarning[]
}

export interface GeneratePlanRequest {
  startTerm: number
  numTerms?: number // defaults to 1
}

export interface SavePlanRequest {
  name: string
  term: Term
  year: number
  sectionIds: number[]
  reviewed?: boolean
}

export interface SavedPlan {
  id: number
  name: string
  term: Term
  year: number
  totalUnits: number
  needsReview: boolean
  updatedAt: string
  sections: CatalogSection[]
  check: PlanCheckResponse
}
