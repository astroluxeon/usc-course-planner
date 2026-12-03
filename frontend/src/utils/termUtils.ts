import type { Term } from '../types/enums'

export const termNumbers: Record<Term, number> = { SPRING: 1, SUMMER: 2, FALL: 3 }
export const terms: Term[] = ['SPRING', 'SUMMER', 'FALL']

export function seasonLabel(term: Term) {
  return term[0] + term.slice(1).toLowerCase()
}

export function termLabel({ term, year }: { term: Term; year: number }) {
  return `${seasonLabel(term)} ${year}`
}

export function nextTerm(now = new Date()): { term: Term; year: number } {
  const year = now.getFullYear()
  const month = now.getMonth()
  if (month < 4) return { term: 'SUMMER', year }
  if (month < 8) return { term: 'FALL', year }
  return { term: 'SPRING', year: year + 1 }
}
