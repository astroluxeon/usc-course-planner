import type { CatalogSection } from '../types/Section'
import { dayName, formatRange } from './timeUtils'

export function sectionMeetings(section: CatalogSection): string {
  return section.meetings.map(({ day, start, end, location }) =>
    [dayName(day), formatRange(start, end), location].filter(Boolean).join(' '),
  ).join(', ') || 'Time TBA'
}

export function sectionLabel(section: CatalogSection): string {
  return [`#${section.sectionId}`, section.instructor, sectionMeetings(section)].filter(Boolean).join(' · ')
}

export function groupSections<Key>(sections: CatalogSection[], keyFor: (section: CatalogSection) => Key) {
  const groups = new Map<Key, CatalogSection[]>()
  for (const section of sections) {
    const key = keyFor(section)
    const group = groups.get(key)
    if (group) group.push(section)
    else groups.set(key, [section])
  }
  return groups
}
