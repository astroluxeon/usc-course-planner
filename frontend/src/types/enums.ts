// Matches the enum values used by the Java backend.
export type CourseStatus = 'COMPLETED' | 'INPROGRESS' | 'TRANSFERRED'
export type RequirementType = 'GE' | 'MAJOR' | 'MINOR' | 'ELECTIVE'
export type SectionType = 'LECTURE' | 'DISCUSSION' | 'LAB' | 'QUIZ'
export type Term = 'FALL' | 'SPRING' | 'SUMMER'

export const requirementLabels = {
  GE: 'GE', PRE_MAJOR: 'Pre-major', MAJOR: 'Major', MINOR: 'Minor', ELECTIVE: 'Elective',
} as const
