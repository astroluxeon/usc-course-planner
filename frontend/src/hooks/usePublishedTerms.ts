import { useEffect, useState } from 'react'
import { getJson, errorMessage } from '../services/apiClient'
import type { Term } from '../types/enums'

export interface PublishedTerm { termCode: number; term: Term; year: number; sectionCount: number }

export function usePublishedTerms() {
  const [terms, setTerms] = useState<PublishedTerm[]>()
  const [termsError, setError] = useState('')
  useEffect(() => {
    const controller = new AbortController()
    getJson<PublishedTerm[]>('/api/courses/terms', controller.signal)
      .then(value => { if (!controller.signal.aborted) setTerms(value) })
      .catch(error => { if (!controller.signal.aborted) setError(errorMessage(error)) })
    return () => controller.abort()
  }, [])
  return { terms, termsError }
}
