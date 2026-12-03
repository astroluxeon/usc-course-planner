// Major, minor, completed courses, and remaining requirements.
//
// Mirrors the JSON from POST /api/academic-record/stars, which is the Java record
// StarsReport (backend/src/main/java/.../parser/StarsReport.java). Field names here
// must stay in step with the field names there.
import type { CourseStatus, RequirementType, Term } from './enums'

/** Where the course title we were given came from. */
export type TitleSource =
  /** Full title, looked up in the course catalog by code. */
  | 'CATALOG'
  /**
   * Found in the catalog, but the catalog's title is exactly 60 characters, the
   * length at which some of USC's own records are stored cut off. Shown with the
   * same hint as a STARS-shortened title, because it can't be proven complete.
   */
  | 'CATALOG_TRUNCATED'
  /** Comfortably short, so STARS printed it whole. */
  | 'STARS'
  /**
   * Long enough that STARS may have cut it off, and the catalog doesn't have the
   * course so the backend couldn't check. Show it with a hint, not as a correction.
   */
  | 'STARS_TRUNCATED'

/** Header fields from the top of the STARS report. */
export interface StarsStudent {
  name: string | null
  programCode: string | null
  degree: string | null
  major: string | null
  minor: string | null
  catalogYear: string | null
  entranceTerm: string | null
  classLevel: string | null
  preparedOn: string | null
}

/** Degree-level unit and GPA totals. Any of these can be absent from a report. */
export interface StarsUnits {
  required: number | null
  earned: number | null
  inProgress: number | null
  needed: number | null
  transferred: number | null
  cumulativeGpa: number | null
}

export interface StarsCourse {
  /** Normalized code, e.g. "CSCI 103L". Transfer rows keep their STARS identifier. */
  code: string
  /** The code exactly as STARS printed it, e.g. "CSCI103". */
  rawCode: string
  title: string
  titleSource: TitleSource
  units: number
  /** Letter grade, or "RG" for current registration and "TR" for transfer credit. */
  grade: string
  /** STARS course flag such as ">IP" for in progress, when there is one. */
  flag: string | null
  status: CourseStatus
  term: Term
  year: number
  /** Five-digit STARS term code, e.g. "20263". Sorts chronologically. */
  termCode: string
  /** STARS suffix letters: L for a lab, G for a GE course, and so on. */
  suffixes: string[]
  /** False for AP and transfer rows, which have no USC catalog entry. */
  uscCourse: boolean
}

export interface StarsSubRequirement {
  number: number
  /** "+" met, "-" not met, prefixed with "IP" when something is in progress. */
  status: string | null
  title: string
  courseCodes: string[]
  /** What's still outstanding, e.g. "1 COURSE" or "8.00 UNITS". */
  needs: string | null
  /** The choices exactly as STARS listed them, including categories and ranges. */
  selectFromRaw: string | null
  /** Individual course codes from selectFromRaw; empty for a category or a range. */
  selectFrom: string[]
}

export interface StarsRequirement {
  /** "OK" complete, "NO" incomplete, "IP" in progress. */
  status: string | null
  title: string
  subRequirements: StarsSubRequirement[]
}

export interface StarsReport {
  student: StarsStudent
  units: StarsUnits
  courses: StarsCourse[]
  requirements: StarsRequirement[]
  /** Things worth telling the student about how the report was read. */
  warnings: string[]
}

/** True when the title shown for this course may be missing characters off the end. */
export function titleMayBeTruncated(course: StarsCourse): boolean {
  return course.titleSource === 'STARS_TRUNCATED' || course.titleSource === 'CATALOG_TRUNCATED'
}

export interface AcademicRecord {
  id: number
  major: string | null
  minor: string | null
  updatedAt: string
  courses: {
    courseId: string
    status: CourseStatus
    title: string | null
    units: number | null
    term: Term | null
    year: number | null
  }[]
  requirements: {
    id: number
    type: RequirementType
    description: string
    coursesNeeded: number
    unitsNeeded: number
    tag: string | null
    courseOptions: string[]
  }[]
}

export interface CourseEligibility {
  courseId: string
  recordedStatus: CourseStatus | null
  eligible: boolean
  missingPrerequisiteCourseIds: string[]
}
