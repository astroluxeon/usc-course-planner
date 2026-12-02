// A one-term plan for building and testing the plan view until the plan generator returns
// section meeting times. MATH 225 overlaps CSCI 270 on purpose so the conflict UI shows up,
// and swapping in MATH 226 fixes it.
import type { PlanView, PlanViewCourse } from '../types/PlanView'

const math226: PlanViewCourse = {
  courseId: 'MATH 226',
  name: 'Calculus III',
  units: 4,
  requirementType: 'MAJOR',
  requirementName: 'Math requirement',
  alternatives: [],
  sections: [
    {
      sectionId: '39600',
      type: 'LECTURE',
      instructor: 'TBA',
      meetings: [{ days: ['TUESDAY', 'THURSDAY'], start: '10:00', end: '11:50' }],
    },
  ],
}

const ahis120: PlanViewCourse = {
  courseId: 'AHIS 120',
  name: 'Foundations of Western Art',
  units: 4,
  requirementType: 'GE',
  requirementName: 'GE-A',
  alternatives: [],
  sections: [
    {
      sectionId: '10021',
      type: 'LECTURE',
      instructor: 'TBA',
      meetings: [{ days: ['TUESDAY', 'THURSDAY'], start: '12:30', end: '13:50' }],
    },
  ],
}

const arlt100: PlanViewCourse = {
  courseId: 'ARLT 100',
  name: 'Seeing and Being Seen',
  units: 4,
  requirementType: 'GE',
  requirementName: 'GE-A',
  alternatives: [],
  sections: [
    {
      sectionId: '10230',
      type: 'LECTURE',
      instructor: 'TBA',
      meetings: [{ days: ['FRIDAY'], start: '10:00', end: '12:50' }],
    },
  ],
}

export const SAMPLE_PLAN: PlanView = {
  planId: 'sample',
  title: 'Spring 2027 Schedule – Option 1',
  termLabel: 'Spring 2027',
  isSample: true,
  courses: [
    {
      courseId: 'CSCI 201',
      name: 'Principles of Software Development',
      units: 4,
      requirementType: 'MAJOR',
      requirementName: 'Major core',
      alternatives: [],
      sections: [
        {
          sectionId: '29930',
          type: 'LECTURE',
          instructor: 'TBA',
          meetings: [{ days: ['TUESDAY', 'THURSDAY'], start: '14:00', end: '15:50' }],
        },
      ],
    },
    {
      courseId: 'CSCI 270',
      name: 'Introduction to Algorithms and Theory of Computing',
      units: 4,
      requirementType: 'MAJOR',
      requirementName: 'Major core',
      alternatives: [],
      sections: [
        {
          sectionId: '29940',
          type: 'LECTURE',
          instructor: 'TBA',
          meetings: [{ days: ['MONDAY', 'WEDNESDAY'], start: '12:00', end: '13:50' }],
        },
      ],
    },
    {
      courseId: 'MATH 225',
      name: 'Linear Algebra and Linear Differential Equations',
      units: 4,
      requirementType: 'MAJOR',
      requirementName: 'Math requirement',
      alternatives: [math226],
      sections: [
        {
          sectionId: '39550',
          type: 'LECTURE',
          instructor: 'TBA',
          meetings: [{ days: ['MONDAY', 'WEDNESDAY', 'FRIDAY'], start: '13:00', end: '13:50' }],
        },
        {
          sectionId: '39555',
          type: 'DISCUSSION',
          instructor: 'TBA',
          meetings: [{ days: ['TUESDAY'], start: '16:00', end: '16:50' }],
        },
      ],
    },
    {
      courseId: 'WRIT 150',
      name: 'Writing and Critical Reasoning',
      units: 4,
      requirementType: 'GE',
      requirementName: 'Writing',
      alternatives: [ahis120, arlt100],
      sections: [
        {
          sectionId: '64001',
          type: 'LECTURE',
          instructor: 'TBA',
          meetings: [{ days: ['MONDAY', 'WEDNESDAY'], start: '08:00', end: '09:50' }],
        },
      ],
    },
  ],
}
