// Shared HTTP client configuration for the Spring Boot backend.
// Sends the session cookie on every request and, for POST/PUT/PATCH/DELETE, copies the
// XSRF-TOKEN cookie into the X-XSRF-TOKEN header as the backend's CSRF setup expects.

export const API_BASE_URL: string = import.meta.env.VITE_API_BASE_URL ?? ''

/** An error response from the backend; message is the {"error": "..."} text when there is one. */
export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

function readCookie(name: string): string | null {
  const match = document.cookie.split('; ').find((c) => c.startsWith(`${name}=`))
  return match ? decodeURIComponent(match.slice(name.length + 1)) : null
}

/**
 * Exported so the STARS upload can reuse it. That upload goes out over
 * XMLHttpRequest rather than apiRequest, because fetch cannot report upload
 * progress and a student on a slow connection should see the bar move.
 */
export async function csrfToken(): Promise<string | null> {
  const existing = readCookie('XSRF-TOKEN')
  if (existing) return existing
  // The cookie is set by any backend response; this endpoint exists to get one before the first write.
  await fetch(`${API_BASE_URL}/api/auth/csrf`, { credentials: 'include' }).catch(() => undefined)
  return readCookie('XSRF-TOKEN')
}

export async function apiRequest<T>(
  method: string,
  path: string,
  body?: unknown,
  signal?: AbortSignal,
): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (method !== 'GET') {
    const token = await csrfToken()
    if (token) headers['X-XSRF-TOKEN'] = token
  }

  let response: Response
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      credentials: 'include',
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
    })
  } catch (error) {
    if (signal?.aborted) throw error
    throw new ApiError(0, 'Could not reach the server. Check your connection and try again.')
  }

  if (!response.ok) {
    const data = await response.json().catch(() => null)
    throw new ApiError(response.status, data?.error ?? `Request failed (HTTP ${response.status}).`)
  }
  if (response.status === 204) return undefined as T
  if (!response.headers.get('content-type')?.includes('application/json')) {
    throw new ApiError(
      response.status,
      'The server did not return JSON. Check that the backend is running and the API proxy points to its port.',
    )
  }
  return response.json() as Promise<T>
}

/** Search requests share the API base, session cookies, and errors, and can cancel obsolete results. */
export function getJson<T>(path: string, signal?: AbortSignal): Promise<T> {
  return apiRequest<T>('GET', path, undefined, signal)
}

export function errorMessage(error: unknown): string {
  return error instanceof Error ? error.message : 'Something went wrong. Please try again.'
}
