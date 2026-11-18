import type { GeneratePlanRequest, GeneratedPlan } from '../types/Plan'

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080'

export async function generatePlan(request: GeneratePlanRequest): Promise<GeneratedPlan> {
  const response = await fetch(`${API_BASE_URL}/api/plans/generate`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    credentials: 'include',
    body: JSON.stringify(request),
  })
  if (!response.ok) {
    const body = await response.json().catch(() => null)
    throw new Error(body?.error ?? `Plan generation failed (HTTP ${response.status})`)
  }
  return response.json()
}
