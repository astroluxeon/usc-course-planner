import type { Plan } from '../types/Plan'
import type { Preferences } from '../types/Preferences'
import { getOptional, request } from './apiClient'

export const getCurrentPlan = (signal: AbortSignal) => getOptional<Plan>('/plans/current', signal)
export const getPlan = (id: string, signal: AbortSignal) =>
  getOptional<Plan>(`/plans/${encodeURIComponent(id)}`, signal)

export function generatePlan(academicRecordId: string, preferences: Preferences, signal: AbortSignal) {
  return request<Plan>('/plans/generate', {
    method: 'POST',
    body: JSON.stringify({ academicRecordId, preferences }),
    signal,
  })
}

export const savePlan = (plan: Plan) =>
  request<Plan>(`/plans/${encodeURIComponent(plan.id)}`, { method: 'PUT', body: JSON.stringify(plan) })
