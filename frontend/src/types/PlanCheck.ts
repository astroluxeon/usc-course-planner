// Request and response of POST /api/plans/check, which finds conflicts in one term of a plan.
import type { SectionType } from './enums'
import type { DayOfWeek, PreferencesInput } from './Preferences'

/** No days or no times means TBA. Times are "HH:mm". */
export interface Meeting {
  days: DayOfWeek[]
  start: string | null
  end: string | null
  location?: string | null
}

export interface PlanSection {
  sectionId: string
  /** Omit to use the catalog's section type. */
  type?: SectionType
  instructor?: string
  /** Omit to use the catalog's meeting times; [] means TBA. */
  meetings?: Meeting[]
}

/** Only courseId and sectionIds are required; the backend fills in the rest from the catalog. */
export interface PlanCheckCourse {
  courseId: string
  name?: string | null
  units?: number | null
  sections: PlanSection[]
}

/** A course as the backend returns it, with everything filled in. */
export interface ResolvedPlanCourse {
  courseId: string
  name: string | null
  units: number
  sections: (PlanSection & { meetings: Meeting[] })[]
}

export interface PlanCheckRequest {
  term?: import('./enums').Term
  year?: number
  courses: PlanCheckCourse[]
  /** Omit to use the signed-in student's saved preferences. */
  preferences?: PreferencesInput
}

export type PlanIssueKind =
  | 'TIME_CONFLICT'
  | 'DUPLICATE_COURSE'
  | 'MISSING_SECTION_COMPONENT'
  | 'INVALID_SECTION_SELECTION'
  | 'MISSING_PREREQUISITE'
  | 'ALREADY_RECORDED'
  | 'ACADEMIC_RECORD_MISSING'
  | 'UNAVAILABLE_TIME'
  | 'DAY_OFF'
  | 'OUTSIDE_PREFERRED_HOURS'
  | 'EXCLUDED_COURSE'
  | 'BELOW_MIN_UNITS'
  | 'ABOVE_MAX_UNITS'

export interface PlanIssue {
  /** ERROR: the plan can't be attended as is. WARNING: it goes against a preference. */
  severity: 'ERROR' | 'WARNING'
  kind: PlanIssueKind
  courseIds: string[]
  sectionIds: string[]
  days: DayOfWeek[]
  start: string | null
  end: string | null
  message: string
}

export interface PlanCheckResponse {
  valid: boolean
  totalUnits: number
  minUnits: number
  maxUnits: number
  issues: PlanIssue[]
  /** The checked courses, in request order, with names, units and meetings from the catalog. */
  courses: ResolvedPlanCourse[]
}
