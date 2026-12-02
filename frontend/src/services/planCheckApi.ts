// Backend request for checking one term of a plan for conflicts.
import type { PlanCheckRequest, PlanCheckResponse } from '../types/PlanCheck'
import { apiRequest } from './apiClient'

export function checkPlan(request: PlanCheckRequest, signal?: AbortSignal): Promise<PlanCheckResponse> {
  return apiRequest<PlanCheckResponse>('POST', '/api/plans/check', request, signal)
}
