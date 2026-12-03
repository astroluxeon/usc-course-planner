import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router'
import ErrorMessage from '../components/common/ErrorMessage'
import LoadingIndicator from '../components/common/LoadingIndicator'
import ScheduleEditor from '../components/plans/ScheduleEditor'
import TermFields from '../components/plans/TermFields'
import { useSchedulePreferences } from '../hooks/useSchedulePreferences'
import { getAcademicRecord } from '../services/academicRecordApi'
import { errorMessage } from '../services/apiClient'
import { generatePlan } from '../services/planApi'
import type { GeneratedPlan } from '../types/Plan'
import { generatedCourses } from '../utils/scheduleUtils'
import { termLabel } from '../utils/termUtils'
import { usePublishedTerms } from '../hooks/usePublishedTerms'

export default function GenerateSchedulePage() {
  const { terms, termsError } = usePublishedTerms()
  const [selectedCode, setSelectedCode] = useState<number>()
  const selectedTerm = terms?.find(item => item.termCode === selectedCode) ?? terms?.[0]
  const [hasRecord, setHasRecord] = useState<boolean>()
  const [recordError, setRecordError] = useState('')
  const [generated, setGenerated] = useState<{ plan: GeneratedPlan; revision: number }>()
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')
  const { preferences, preferencesError } = useSchedulePreferences()

  useEffect(() => {
    const controller = new AbortController()
    getAcademicRecord(controller.signal)
      .then(record => { if (!controller.signal.aborted) setHasRecord(Boolean(record)) })
      .catch(failure => { if (!controller.signal.aborted) setRecordError(errorMessage(failure)) })
    return () => controller.abort()
  }, [])

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (pending || !selectedTerm) return
    setPending(true)
    setError('')
    try {
      const plan = await generatePlan({ startTerm: selectedTerm.termCode })
      setGenerated(previous => ({ plan, revision: (previous?.revision ?? 0) + 1 }))
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setPending(false)
    }
  }

  const plan = generated?.plan
  return (
    <>
      <div className="page-heading">
        <div>
          <h1>Generate a schedule</h1>
          <p>Choose one published semester. Your schedule uses its available sections, your STARS record, and saved preferences.</p>
        </div>
        <Link to="/preferences">Edit preferences</Link>
      </div>
      <ErrorMessage message={preferencesError || recordError || termsError} />
      {!terms && !termsError && <LoadingIndicator label="Loading published semesters…" />}
      {terms?.length === 0 && <p className="notice">No section data is loaded for the current or next semester. Schedules will be available after the catalog is published and imported.</p>}
      {hasRecord === undefined && !recordError && <LoadingIndicator label="Loading your academic record…" />}
      {hasRecord === false && (
        <p className="notice">Upload your <Link to="/stars">STARS report</Link> to generate schedules, or <Link to="/plans/new">build one manually</Link>.</p>
      )}
      {hasRecord && selectedTerm && terms && (
        <form className="panel form-stack" onSubmit={submit}>
          <fieldset className="planner-fields" disabled={pending}>
            <TermFields term={selectedTerm.term} year={String(selectedTerm.year)} options={terms}
              onChange={value => setSelectedCode(value.termCode)} />
            <button className="button primary">{pending ? 'Generating…' : plan ? 'Regenerate' : 'Generate'}</button>
          </fieldset>
          {plan && <p className="muted">Regenerating replaces this unsaved preview.</p>}
          <ErrorMessage message={error} />
        </form>
      )}
      {plan && plan.warnings.length > 0 && (
        <section className="panel form-stack">
          <h2>Generation warnings</h2>
          <ul className="planner-list">
            {plan.warnings.map((warning, index) => <li key={index}>{warning.message}</li>)}
          </ul>
        </section>
      )}
      {plan && plan.terms.length === 0 && <p className="notice">No schedules could be generated for these settings.</p>}
      {plan?.terms[0]?.courses.length === 0 && <p className="notice">No eligible courses with complete, conflict-free published sections were found. Review the warnings or build a schedule manually.</p>}
      {plan && plan.terms.length === 1 && terms && (
        <section className="form-stack" aria-label="Generated schedule">
          <h2>{termLabel(plan.terms[0])} schedule preview</h2>
          <ScheduleEditor key={`${generated.revision}:${plan.terms[0].termCode}`}
            initialTerm={plan.terms[0].term} initialYear={plan.terms[0].year} initialCourses={generatedCourses(plan.terms[0])}
            generated preferences={preferences} availableTerms={terms} />
        </section>
      )}
    </>
  )
}
