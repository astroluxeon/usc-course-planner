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
import { nextTerm, termLabel, termNumbers } from '../utils/termUtils'

export default function GenerateSchedulePage() {
  const [{ term: initialTerm, year: initialYear }] = useState(nextTerm)
  const [term, setTerm] = useState(initialTerm)
  const [year, setYear] = useState(String(initialYear))
  const [numTerms, setNumTerms] = useState('1')
  const [hasRecord, setHasRecord] = useState<boolean>()
  const [recordError, setRecordError] = useState('')
  const [generated, setGenerated] = useState<{ plan: GeneratedPlan; revision: number }>()
  const [activeTerm, setActiveTerm] = useState<number>()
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
    if (pending) return
    setPending(true)
    setError('')
    try {
      const plan = await generatePlan({ startTerm: Number(year) * 10 + termNumbers[term], numTerms: Number(numTerms) })
      setGenerated(previous => ({ plan, revision: (previous?.revision ?? 0) + 1 }))
      setActiveTerm(plan.terms[0]?.termCode)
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
          <h1>Generate schedules</h1>
          <p>Choose a starting term and preview suggestions based on your STARS record and saved preferences.</p>
        </div>
        <Link to="/preferences">Edit preferences</Link>
      </div>
      <ErrorMessage message={preferencesError || recordError} />
      {hasRecord === undefined && !recordError && <LoadingIndicator label="Loading your academic record…" />}
      {hasRecord === false && (
        <p className="notice">Upload your <Link to="/stars">STARS report</Link> to generate schedules, or <Link to="/plans/new">build one manually</Link>.</p>
      )}
      {hasRecord && (
        <form className="panel form-stack" onSubmit={submit}>
          <fieldset className="planner-fields" disabled={pending}>
            <TermFields term={term} year={year} onTerm={setTerm} onYear={setYear} />
            <label>Number of terms<input type="number" min={1} max={12} required value={numTerms}
              onChange={event => setNumTerms(event.target.value)} /></label>
            <button className="button primary">{pending ? 'Generating…' : plan ? 'Regenerate' : 'Generate'}</button>
          </fieldset>
          {plan && <p className="muted">Regenerating replaces your unsaved previews.</p>}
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
      {plan && plan.terms.length > 0 && (
        <section className="form-stack" aria-label="Generated schedules">
          <div className="split-heading">
            <h2>Schedule previews</h2>
            {plan.terms.length > 1 && (
              <div className="planner-field">
                <label htmlFor="preview-term">Preview term</label>
                <select id="preview-term" value={activeTerm} onChange={event => setActiveTerm(Number(event.target.value))}>
                  {plan.terms.map(item => <option key={item.termCode} value={item.termCode}>{termLabel(item)}</option>)}
                </select>
              </div>
            )}
          </div>
          {plan.terms.map(item => (
            <ScheduleEditor key={`${generated.revision}:${item.termCode}`} active={item.termCode === activeTerm}
              initialTerm={item.term} initialYear={item.year} initialCourses={generatedCourses(item)}
              generated preferences={preferences} />
          ))}
        </section>
      )}
    </>
  )
}
