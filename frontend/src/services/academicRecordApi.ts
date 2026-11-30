// Backend requests for STARS uploads and academic records.
import type { StarsReport } from '../types/AcademicRecord'
import { ApiError, apiUrl, errorMessageFrom, parseJsonSafely } from './apiClient'

/** Kept in step with StarsReportService.MAX_UPLOAD_BYTES on the backend. */
export const MAX_UPLOAD_BYTES = 10 * 1024 * 1024

const STARS_UPLOAD_PATH = '/api/academic-record/stars'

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

/**
 * Uploads a STARS PDF and returns the parsed report.
 *
 * Uses XMLHttpRequest rather than fetch because fetch gives no upload progress,
 * and a student on a slow connection should see the bar move. onProgress is called
 * with 0-100 while the bytes go up; once it reaches 100 the server is parsing, so
 * the caller should switch to an indeterminate state.
 */
export function uploadStarsReport(
  file: File,
  onProgress?: (percent: number) => void,
): StarsUpload {
  const request = new XMLHttpRequest()
  const body = new FormData()
  body.append('file', file, file.name)

  const result = new Promise<StarsReport>((resolve, reject) => {
    request.open('POST', apiUrl(STARS_UPLOAD_PATH))
    request.responseType = 'text'
    request.withCredentials = true
    request.setRequestHeader('Accept', 'application/json')

    if (onProgress) {
      request.upload.addEventListener('progress', (event) => {
        if (event.lengthComputable && event.total > 0) {
          onProgress(Math.round((event.loaded / event.total) * 100))
        }
      })
      request.upload.addEventListener('load', () => onProgress(100))
    }

    request.addEventListener('load', () => {
      const parsed = parseJsonSafely(request.responseText)
      if (request.status >= 200 && request.status < 300) {
        if (parsed === null) {
          reject(new ApiError('The server sent back something we could not read.', request.status))
          return
        }
        resolve(parsed as StarsReport)
        return
      }
      reject(new ApiError(errorMessageFrom(parsed, request.status), request.status))
    })

    request.addEventListener('error', () => {
      reject(new ApiError(errorMessageFrom(null, 0), 0))
    })

    request.addEventListener('abort', () => {
      reject(new ApiError('Upload cancelled.', 0))
    })

    request.addEventListener('timeout', () => {
      reject(new ApiError('The upload timed out. Try again.', 0))
    })

    request.send(body)
  })

  return { result, abort: () => request.abort() }
}
