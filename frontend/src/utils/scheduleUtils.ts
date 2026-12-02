import type { SavedPlan, PlannedTerm } from '../types/Plan'
import type { PlanViewCourse } from '../types/PlanView'
import type { CatalogSection } from '../types/Section'

import { groupSections } from './sectionUtils'
export function toPlanSection(section: CatalogSection) {
  return {
    sectionId: String(section.sectionId),
    type: section.type,
    instructor: section.instructor ?? undefined,
    meetings: section.meetings.map(meeting => ({ ...meeting, days: [meeting.day] })),
  }
}

export function savedCourses(plan: SavedPlan): PlanViewCourse[] {
  const sections = groupSections(plan.sections, section => section.courseCode.toUpperCase())
  return plan.check.courses.map(course => {
    const catalogSections = sections.get(course.courseId.toUpperCase()) ?? []
    return {
      ...course,
      courseId: catalogSections[0]?.courseCode ?? course.courseId,
      sections: catalogSections.map(toPlanSection),
      requirementType: null,
    }
  })
}

export function generatedCourses(term: PlannedTerm): PlanViewCourse[] {
  return term.courses.map(course => ({
    courseId: course.courseId,
    name: course.name,
    units: course.units,
    requirementType: course.requirementType,
    requirementName: course.requirementName ?? undefined,
    alternativeCourseIds: course.alternativeCourseIds,
    sections: course.sectionIds.map(sectionId => ({ sectionId })),
  }))
}

export function planSectionIds(courses: PlanViewCourse[]): number[] {
  return courses.flatMap(course => course.sections.map(section => Number(section.sectionId)))
}
