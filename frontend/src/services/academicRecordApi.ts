// Backend requests for STARS uploads and academic records.
import type { AcademicRecord, CourseEligibility, StarsReport } from '../types/AcademicRecord'
import { API_BASE_URL, ApiError, apiRequest, csrfToken, getJson } from './apiClient'

/** Kept in step with StarsReportService.MAX_UPLOAD_BYTES on the backend. */
export const MAX_UPLOAD_BYTES = 10 * 1024 * 1024

const STARS_UPLOAD_PATH = '/api/academic-record/stars'

/** Reloads the signed-in user's last successful upload; 204 means there is no saved report. */
export async function getSavedStarsReport(signal?: AbortSignal): Promise<StarsReport | null> {
  return (await apiRequest<StarsReport | undefined>('GET', STARS_UPLOAD_PATH, undefined, signal)) ?? null
}

export interface StarsUpload {
  /** Resolves with the parsed report, or rejects with an ApiError. */
  readonly result: Promise<StarsReport>
  /** Cancels the request; result rejects with an ApiError whose status is 0. */
  abort: () => void
}

/**
 * Rejects obviously wrong files before spending an upload on them.
 *
 * @returns a message to show the student, or null when the file looks fine
 */
export function validateStarsFile(file: File): string | null {
  const isPdf = file.type === 'application/pdf' || file.name.toLowerCase().endsWith('.pdf')
  if (!isPdf) {
    return 'That file isn’t a PDF. In STARS, use "Print Report" and save it as a PDF.'
  }
  if (file.size === 0) {
    return 'That file is empty. Save the report from STARS again.'
  }
  if (file.size > MAX_UPLOAD_BYTES) {
    const mb = (file.size / (1024 * 1024)).toFixed(1)
    return `That file is ${mb} MB. STARS reports are well under 10 MB.`
  }
  return null
}

/** The shared error body is {"error": "..."}; fall back to the status when it's absent. */
function messageFor(responseText: string, status: number): string {
  try {
    const body: unknown = JSON.parse(responseText)
    if (body !== null && typeof body === 'object' && 'error' in body) {
      const text = (body as { error?: unknown }).error
      if (typeof text === 'string' && text.trim() !== '') return text
    }
  } catch {
    // not JSON; fall through to the status-based wording
  }
  if (status === 0) return 'Could not reach the server. Check your connection and try again.'
  if (status === 401) return 'You need to be signed in to upload a report.'
  if (status === 403) return 'Your session has expired. Reload the page and sign in again.'
  if (status === 413) return 'That file is too large to upload.'
  if (status >= 500) return 'The server had a problem reading that report. Try again in a moment.'
  return `The upload failed (HTTP ${status}).`
}

/**
 * Uploads a STARS PDF, saves the academic record, and returns the parsed report.
 *
 * Uses XMLHttpRequest rather than apiRequest because fetch reports no upload
 * progress, and a student on a slow connection should see the bar move.
 * onProgress is called with 0-100 while the bytes go up; once it reaches 100 the
 * server is parsing, so the caller should switch to an indeterminate state.
 *
 * Content-Type is deliberately left unset so the browser writes the multipart
 * boundary itself. The CSRF token is fetched first because Spring Security
 * rejects a POST without the X-XSRF-TOKEN header before it reaches a controller.
 */
export function uploadStarsReport(
  file: File,
  onProgress?: (percent: number) => void,
): StarsUpload {
  const request = new XMLHttpRequest()
  const body = new FormData()
  body.append('file', file, file.name)
  let cancelled = false

  const result = new Promise<StarsReport>((resolve, reject) => {
    if (onProgress) {
      request.upload.addEventListener('progress', (event) => {
        if (event.lengthComputable && event.total > 0) {
          onProgress(Math.round((event.loaded / event.total) * 100))
        }
      })
      request.upload.addEventListener('load', () => onProgress(100))
    }

    request.addEventListener('load', () => {
      if (request.status >= 200 && request.status < 300) {
        try {
          resolve(JSON.parse(request.responseText) as StarsReport)
        } catch {
          reject(new ApiError(request.status, 'The server sent back something we could not read.'))
        }
        return
      }
      reject(new ApiError(request.status, messageFor(request.responseText, request.status)))
    })
    request.addEventListener('error', () => reject(new ApiError(0, messageFor('', 0))))
    request.addEventListener('abort', () => reject(new ApiError(0, 'Upload cancelled.')))
    request.addEventListener('timeout', () => reject(new ApiError(0, 'The upload timed out. Try again.')))

    void (async () => {
      const token = await csrfToken()
      // abort() can land while the token request is still in flight, and calling
      // abort() on an unopened request fires no event, so settle it here instead.
      if (cancelled) {
        reject(new ApiError(0, 'Upload cancelled.'))
        return
      }
      request.open('POST', `${API_BASE_URL}${STARS_UPLOAD_PATH}`)
      request.responseType = 'text'
      request.withCredentials = true
      request.setRequestHeader('Accept', 'application/json')
      if (token !== null) request.setRequestHeader('X-XSRF-TOKEN', token)
      request.send(body)
    })().catch(reject)
  })

  return {
    result,
    abort: () => {
      cancelled = true
      request.abort()
    },
  }
}

export function getAcademicRecord(signal?: AbortSignal) {
  return getJson<AcademicRecord | undefined>('/api/academic-record', signal)
}

export function getCourseEligibility(courseId: string, assumeInProgressCompleted: boolean, signal?: AbortSignal) {
  const params = new URLSearchParams({ courseId, assumeInProgressCompleted: String(assumeInProgressCompleted) })
  return getJson<CourseEligibility>(`/api/academic-record/eligibility?${params}`, signal)
}
