import type { GeneratePlanRequest, GeneratedPlan, SavedPlan, SavePlanRequest } from '../types/Plan'
import { apiRequest, getJson } from './apiClient'

const plansPath = '/api/plans'

export function generatePlan(request: GeneratePlanRequest) {
  return apiRequest<GeneratedPlan>('POST', `${plansPath}/generate`, request)
}

export function getPlans(signal?: AbortSignal) {
  return getJson<SavedPlan[]>(plansPath, signal)
}

export function getCurrentPlan(signal?: AbortSignal) {
  return getJson<SavedPlan | undefined>(`${plansPath}/current`, signal)
}

export function getPlan(id: string, signal?: AbortSignal) {
  return getJson<SavedPlan>(`${plansPath}/${encodeURIComponent(id)}`, signal)
}

export function savePlan(request: SavePlanRequest, id?: number) {
  return id === undefined
    ? apiRequest<SavedPlan>('POST', plansPath, request)
    : apiRequest<SavedPlan>('PUT', `${plansPath}/${id}`, request)
}

export function removePlanSection(id: number, sectionId: number) {
  return apiRequest<SavedPlan>('DELETE', `${plansPath}/${id}/sections/${sectionId}`)
}

export function deletePlan(id: number) {
  return apiRequest<void>('DELETE', `${plansPath}/${id}`)
}
