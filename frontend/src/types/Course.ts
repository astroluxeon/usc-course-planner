import type { RequirementType } from './enums'
import type { MeetingTime } from './MeetingTime'

export interface Course {
  id: string
  code: string
  name: string
  description: string
  units: number
  requirementType: RequirementType
  department?: string
  meetingTimes?: MeetingTime[]
  prerequisites?: string[]
}
