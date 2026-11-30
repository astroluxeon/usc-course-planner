// Shared HTTP client configuration for the Spring Boot backend.
//
// The base URL comes from VITE_API_BASE_URL so the dev server, a preview build and
// production can point at different backends without a code change. With Vite,
// variables must be prefixed VITE_ to reach the browser.

const DEFAULT_BASE_URL = 'http://localhost:8080'

export const apiBaseUrl: string =
  (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(/\/+$/, '') ?? DEFAULT_BASE_URL

export function apiUrl(path: string): string {
  return `${apiBaseUrl}${path.startsWith('/') ? path : `/${path}`}`
}

/**
 * An error carrying something worth showing the user.
 *
 * The backend answers a rejected upload with {"message": "..."} written for a
 * student to read, so that message is preferred over any generic HTTP wording.
 */
export class ApiError extends Error {
  readonly status: number

  constructor(message: string, status: number) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

/** Pulls the backend's message out of an error body, falling back to the status. */
export function errorMessageFrom(body: unknown, status: number): string {
  if (body && typeof body === 'object' && 'message' in body) {
    const message = (body as { message?: unknown }).message
    if (typeof message === 'string' && message.trim() !== '') return message
  }
  if (status === 0) return 'Could not reach the server. Check that the backend is running.'
  if (status === 413) return 'That file is too large to upload.'
  if (status === 401 || status === 403) return 'You need to be signed in to upload a report.'
  if (status >= 500) return 'The server had a problem reading that report. Try again in a moment.'
  return `The upload failed (HTTP ${status}).`
}

export function parseJsonSafely(text: string): unknown {
  try {
    return JSON.parse(text) as unknown
  } catch {
    return null
  }
}
