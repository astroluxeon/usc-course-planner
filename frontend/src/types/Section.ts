import type { SectionType, Term } from './enums'
import type { DayOfWeek } from './Preferences'

export interface CatalogSection {
  sectionId: number
  courseCode: string
  type: SectionType
  term: Term
  year: number
  instructor: string | null
  capacity: number | null
  meetings: { day: DayOfWeek; start: string; end: string; location: string | null }[]
}
