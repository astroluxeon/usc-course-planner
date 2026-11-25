import type { AcademicRecord } from '../types/AcademicRecord'
import { getOptional, request } from './apiClient'

export const getAcademicRecord = (signal: AbortSignal) => getOptional<AcademicRecord>('/academic-record', signal)

export function uploadStarsReport(file: File, signal: AbortSignal) {
  const body = new FormData()
  body.append('file', file)
  return request<AcademicRecord>('/academic-record/stars', { method: 'POST', body, signal })
}
