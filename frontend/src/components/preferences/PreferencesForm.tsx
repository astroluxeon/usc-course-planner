import { useState } from 'react'
import type { FormEvent } from 'react'
import { weekdays } from '../../types/MeetingTime'
import type { MeetingTime } from '../../types/MeetingTime'
import type { Preferences } from '../../types/Preferences'
import ErrorMessage from '../common/ErrorMessage'
import Icon from '../common/Icon'

function courseCodes(value: string) {
  return [...new Set(value.split(/[,\n]+/).map(code => code.trim().replace(/\s+/g, ' ').toUpperCase()).filter(Boolean))]
}

export default function PreferencesForm({ initial, busy, generating, onSubmit }: {
  initial: Preferences
  busy: boolean
  generating: boolean
  onSubmit: (preferences: Preferences, generate: boolean) => void
}) {
  const [times, setTimes] = useState(initial.unavailableTimes)
  const [error, setError] = useState('')

  function updateTime(index: number, patch: Partial<MeetingTime>) {
    setTimes(current => current.map((time, position) => position === index ? { ...time, ...patch } : time))
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    const preferredCourses = courseCodes(String(fields.get('preferred')))
    const excludedCourses = courseCodes(String(fields.get('excluded')))
    if (times.some(time => time.startTime >= time.endTime)) {
      setError('Each unavailable time must end after it starts.')
      return
    }
    if (preferredCourses.some(code => excludedCourses.includes(code))) {
      setError('Remove any course that appears in both course lists.')
      return
    }
    setError('')
    const generate = (event.nativeEvent as SubmitEvent).submitter?.getAttribute('value') === 'generate'
    onSubmit({ maxUnits: Number(fields.get('maxUnits')), unavailableTimes: times, preferredCourses, excludedCourses }, generate)
  }

  return (
    <form className="panel form-stack" onSubmit={submit} aria-busy={busy}>
      <section>
        <h2>Semester limits</h2>
        <label className="short-field">Maximum units per semester
          <input name="maxUnits" type="number" min="1" step="any" defaultValue={initial.maxUnits} disabled={busy} required />
        </label>
      </section>
      <fieldset disabled={busy}>
        <legend>Unavailable times</legend>
        <p className="muted">Block off work, commutes, or other commitments.</p>
        {times.map((time, index) => (
          <div className="time-row" key={index}>
            <label>Day<select value={time.day} onChange={event => updateTime(index, { day: event.target.value as MeetingTime['day'] })}>
              {weekdays.map(day => <option key={day}>{day}</option>)}
            </select></label>
            <label>From<input type="time" value={time.startTime} required onChange={event => updateTime(index, { startTime: event.target.value })} /></label>
            <label>To<input type="time" value={time.endTime} required onChange={event => updateTime(index, { endTime: event.target.value })} /></label>
            <button className="button secondary icon-button" type="button" aria-label={`Remove time block ${index + 1}`}
              onClick={() => setTimes(current => current.filter((_, position) => position !== index))}><Icon name="close" size={17} /></button>
          </div>
        ))}
        <button className="button secondary small" type="button" onClick={() =>
          setTimes(current => [...current, { day: 'Monday', startTime: '09:00', endTime: '10:00' }])}><Icon name="plus" size={16} /> Add time block</button>
      </fieldset>
      <fieldset disabled={busy}>
        <legend>Course choices</legend>
        <p className="muted">Enter course codes separated by commas or line breaks.</p>
        <div className="field-grid">
          <label>Courses to prioritize<textarea name="preferred" rows={3} defaultValue={initial.preferredCourses.join(', ')} placeholder="e.g. CSCI 104, WRIT 150" /></label>
          <label>Courses to avoid<textarea name="excluded" rows={3} defaultValue={initial.excludedCourses.join(', ')} placeholder="e.g. MATH 225" /></label>
        </div>
      </fieldset>
      {error && <ErrorMessage message={error} />}
      <div className="actions">
        <button className="button primary" value="generate" disabled={busy}>{generating ? 'Generating…' : 'Generate plan'}</button>
        <button className="button secondary" value="save" disabled={busy}>Save preferences</button>
      </div>
    </form>
  )
}
