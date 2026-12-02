import type { GeneratePlanRequest, GeneratedPlan } from '../types/Plan'
import { apiRequest } from './apiClient'

export function generatePlan(request: GeneratePlanRequest): Promise<GeneratedPlan> {
  return apiRequest<GeneratedPlan>('POST', '/api/plans/generate', request)
}
