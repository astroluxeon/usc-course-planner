const baseUrl = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/$/, '')

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

export async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  headers.set('Accept', 'application/json')
  if (typeof options.body === 'string') headers.set('Content-Type', 'application/json')

  let response: Response
  try {
    response = await fetch(baseUrl + path, { ...options, headers, credentials: 'include', cache: 'no-store' })
  } catch (error) {
    if (options.signal?.aborted) throw error
    throw new Error('Could not reach the planner service. Try again in a moment.')
  }

  if (response.status === 204) return undefined as T

  const contentType = response.headers.get('content-type') ?? ''
  const data = contentType.includes('json') ? await response.json().catch(() => undefined) : undefined
  if (!response.ok) {
    throw new ApiError(response.status, typeof data?.message === 'string' && data.message
      ? data.message
      : response.status === 401 ? 'Sign in to continue.' : 'The planner service could not complete this request.')
  }
  if (data === undefined) throw new Error('The planner service did not return a JSON response.')
  return data as T
}

export async function getOptional<T>(path: string, signal?: AbortSignal): Promise<T | null> {
  try {
    return await request<T>(path, { signal })
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return null
    throw error
  }
}

export function errorMessage(error: unknown): string {
  return error instanceof Error ? error.message : 'Something went wrong. Try again.'
}
