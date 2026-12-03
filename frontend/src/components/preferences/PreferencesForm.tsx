import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import ErrorMessage from '../common/ErrorMessage'
import LoadingIndicator from '../common/LoadingIndicator'
import {
  clearGuestPreferences,
  getPreferences,
  loadGuestPreferences,
  resetPreferences,
  saveGuestPreferences,
  savePreferences,
} from '../../services/preferencesApi'
import type { DayOfWeek, Preferences, PreferencesInput, TimeRange } from '../../types/Preferences'
import { ALL_DAYS, EMPTY_PREFERENCES } from '../../types/Preferences'
import { useAuth } from '../../hooks/useAuth'
import { dayName, formatRange, shortDay } from '../../utils/timeUtils'

/** Form state: numbers stay strings while typing so an empty box means "no preference". */
interface FormState {
  minUnits: string
  maxUnits: string
  daysOff: DayOfWeek[]
  unavailableTimes: TimeRange[]
  preferredStartTime: string
  preferredEndTime: string
  preferredCourses: string[]
  excludedCourses: string[]
}

function toForm(p: Preferences): FormState {
  return {
    minUnits: p.minUnits?.toString() ?? '',
    maxUnits: p.maxUnits?.toString() ?? '',
    daysOff: p.daysOff,
    unavailableTimes: p.unavailableTimes,
    preferredStartTime: p.preferredStartTime ?? '',
    preferredEndTime: p.preferredEndTime ?? '',
    preferredCourses: p.preferredCourses,
    excludedCourses: p.excludedCourses,
  }
}

function toInput(f: FormState): PreferencesInput {
  return {
    minUnits: f.minUnits.trim() === '' ? null : Number(f.minUnits),
    maxUnits: f.maxUnits.trim() === '' ? null : Number(f.maxUnits),
    daysOff: f.daysOff,
    unavailableTimes: f.unavailableTimes,
    preferredStartTime: f.preferredStartTime || null,
    preferredEndTime: f.preferredEndTime || null,
    preferredCourses: f.preferredCourses,
    excludedCourses: f.excludedCourses,
  }
}

/** Checks the backend can't do for guests; signed-in students get the server's messages too. */
function guestProblem(input: PreferencesInput): string | null {
  const { minUnits, maxUnits } = input
  if (minUnits !== null && (minUnits < 8 || minUnits > 22)) return 'Minimum units must be between 8 and 22.'
  if (maxUnits !== null && (maxUnits < 8 || maxUnits > 22)) return 'Maximum units must be between 8 and 22.'
  if (minUnits !== null && maxUnits !== null && minUnits > maxUnits) {
    return "Minimum units can't be more than maximum units."
  }
  if (input.preferredStartTime && input.preferredEndTime && input.preferredStartTime >= input.preferredEndTime) {
    return 'Preferred start time must be before preferred end time.'
  }
  return null
}

const NEW_RANGE: TimeRange = { day: 'MONDAY', start: '08:00', end: '10:00' }

export default function PreferencesForm() {
  // Collects scheduling preferences such as units, days off, and class times.
  const { user } = useAuth()
  const guest = !user
  const [form, setForm] = useState(() => toForm(guest ? loadGuestPreferences() : EMPTY_PREFERENCES))
  const [loading, setLoading] = useState(!guest)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [status, setStatus] = useState<string | null>(null)
  const [newRange, setNewRange] = useState<TimeRange>(NEW_RANGE)
  const [preferredDraft, setPreferredDraft] = useState('')
  const [excludedDraft, setExcludedDraft] = useState('')

  useEffect(() => {
    if (guest) return
    const controller = new AbortController()
    getPreferences(controller.signal)
      .then((p) => {
        if (!controller.signal.aborted) setForm(toForm(p))
      })
      .catch((e: unknown) => {
        if (!controller.signal.aborted) {
          setError(e instanceof Error ? e.message : 'Could not load your preferences.')
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false)
      })
    return () => controller.abort()
  }, [guest])

  function update(changes: Partial<FormState>) {
    setForm((f) => ({ ...f, ...changes }))
    setStatus(null)
  }

  function toggleDay(day: DayOfWeek) {
    update({
      daysOff: form.daysOff.includes(day) ? form.daysOff.filter((d) => d !== day) : [...form.daysOff, day],
    })
  }

  function addRange() {
    if (newRange.start >= newRange.end) {
      setError('An unavailable time must start before it ends.')
      return
    }
    setError(null)
    update({ unavailableTimes: [...form.unavailableTimes, newRange] })
  }

  function addCourse(list: 'preferredCourses' | 'excludedCourses', raw: string) {
    const id = raw.trim().replace(/\s+/g, ' ').toUpperCase()
    if (!id) return
    const other = list === 'preferredCourses' ? form.excludedCourses : form.preferredCourses
    if (other.includes(id)) {
      setError(`${id} can't be both preferred and excluded.`)
      return
    }
    setError(null)
    if (!form[list].includes(id)) update({ [list]: [...form[list], id] })
    if (list === 'preferredCourses') setPreferredDraft('')
    else setExcludedDraft('')
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    const input = toInput(form)
    setError(null)
    setStatus(null)
    if (guest) {
      const problem = guestProblem(input)
      if (problem) {
        setError(problem)
        return
      }
      setForm(toForm(saveGuestPreferences(input)))
      setStatus('Saved for this tab. Log in to keep your preferences.')
      return
    }
    setSaving(true)
    try {
      setForm(toForm(await savePreferences(input)))
      setStatus('Preferences saved.')
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not save your preferences.')
    } finally {
      setSaving(false)
    }
  }

  async function handleReset() {
    setError(null)
    setStatus(null)
    if (guest) {
      clearGuestPreferences()
      setForm(toForm(EMPTY_PREFERENCES))
      setStatus('Preferences cleared.')
      return
    }
    setSaving(true)
    try {
      await resetPreferences()
      setForm(toForm(EMPTY_PREFERENCES))
      setStatus('Preferences reset to the defaults.')
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not reset your preferences.')
    } finally {
      setSaving(false)
    }
  }

  if (loading) return <LoadingIndicator label="Loading your preferences…" />

  return (
    <form className="card preferences-form" onSubmit={handleSubmit} aria-labelledby="preferences-heading">
      <h2 id="preferences-heading">Schedule preferences</h2>

      <fieldset>
        <legend>Unit limit per semester</legend>
        <p className="hint">Leave blank for the default of 12–18 units. Limits must be between 8 and 22.</p>
        <div className="field-row">
          <label>
            Minimum
            <input
              type="number"
              inputMode="decimal"
              min={8}
              max={22}
              step={0.1}
              placeholder="12"
              value={form.minUnits}
              onChange={(e) => update({ minUnits: e.target.value })}
            />
          </label>
          <label>
            Maximum
            <input
              type="number"
              inputMode="decimal"
              min={8}
              max={22}
              step={0.1}
              placeholder="18"
              value={form.maxUnits}
              onChange={(e) => update({ maxUnits: e.target.value })}
            />
          </label>
        </div>
      </fieldset>

      <fieldset>
        <legend>Days to avoid</legend>
        <div className="day-toggles">
          {ALL_DAYS.map((day) => (
            <label key={day} className="day-toggle">
              <input type="checkbox" checked={form.daysOff.includes(day)} onChange={() => toggleDay(day)} />
              <span title={dayName(day)}>{shortDay(day)}</span>
            </label>
          ))}
        </div>
      </fieldset>

      <fieldset>
        <legend>Unavailable times</legend>
        {form.unavailableTimes.length > 0 && (
          <ul className="chip-list">
            {form.unavailableTimes.map((range, i) => (
              <li key={`${range.day}-${range.start}-${i}`} className="chip">
                {shortDay(range.day)} {formatRange(range.start, range.end)}
                <button
                  type="button"
                  aria-label={`Remove ${dayName(range.day)} ${formatRange(range.start, range.end)}`}
                  onClick={() => update({ unavailableTimes: form.unavailableTimes.filter((_, j) => j !== i) })}
                >
                  ×
                </button>
              </li>
            ))}
          </ul>
        )}
        <div className="field-row">
          <label>
            Day
            <select
              value={newRange.day}
              onChange={(e) => setNewRange({ ...newRange, day: e.target.value as DayOfWeek })}
            >
              {ALL_DAYS.map((day) => (
                <option key={day} value={day}>
                  {dayName(day)}
                </option>
              ))}
            </select>
          </label>
          <label>
            From
            <input
              type="time"
              value={newRange.start}
              onChange={(e) => setNewRange({ ...newRange, start: e.target.value })}
            />
          </label>
          <label>
            To
            <input type="time" value={newRange.end} onChange={(e) => setNewRange({ ...newRange, end: e.target.value })} />
          </label>
          <button type="button" className="button-secondary" onClick={addRange}>
            Add time
          </button>
        </div>
      </fieldset>

      <fieldset>
        <legend>Preferred class hours</legend>
        <p className="hint">Classes outside these hours are flagged but still allowed.</p>
        <div className="field-row">
          <label>
            Earliest start
            <input
              type="time"
              value={form.preferredStartTime}
              onChange={(e) => update({ preferredStartTime: e.target.value })}
            />
          </label>
          <label>
            Latest end
            <input
              type="time"
              value={form.preferredEndTime}
              onChange={(e) => update({ preferredEndTime: e.target.value })}
            />
          </label>
        </div>
      </fieldset>

      <CourseListField
        legend="Preferred courses (take if possible)"
        courses={form.preferredCourses}
        draft={preferredDraft}
        onDraftChange={setPreferredDraft}
        onAdd={() => addCourse('preferredCourses', preferredDraft)}
        onRemove={(id) => update({ preferredCourses: form.preferredCourses.filter((c) => c !== id) })}
      />
      <CourseListField
        legend="Excluded courses (do not want)"
        courses={form.excludedCourses}
        draft={excludedDraft}
        onDraftChange={setExcludedDraft}
        onAdd={() => addCourse('excludedCourses', excludedDraft)}
        onRemove={(id) => update({ excludedCourses: form.excludedCourses.filter((c) => c !== id) })}
        excluded
      />

      <ErrorMessage message={error} />
      {status && (
        <p className="status-message" role="status">
          {status}
        </p>
      )}
      {guest && <p className="hint">You're browsing as a guest, so preferences are kept only in this tab.</p>}

      <div className="form-actions">
        <button type="submit" disabled={saving}>
          {saving ? 'Saving…' : 'Save preferences'}
        </button>
        <button type="button" className="button-secondary" onClick={handleReset} disabled={saving}>
          Reset to defaults
        </button>
      </div>
    </form>
  )
}

interface CourseListFieldProps {
  legend: string
  courses: string[]
  draft: string
  onDraftChange: (value: string) => void
  onAdd: () => void
  onRemove: (courseId: string) => void
  excluded?: boolean
}

function CourseListField({ legend, courses, draft, onDraftChange, onAdd, onRemove, excluded }: CourseListFieldProps) {
  return (
    <fieldset>
      <legend>{legend}</legend>
      {courses.length > 0 && (
        <ul className="chip-list">
          {courses.map((id) => (
            <li key={id} className={excluded ? 'chip chip-excluded' : 'chip'}>
              {id}
              <button type="button" aria-label={`Remove ${id}`} onClick={() => onRemove(id)}>
                ×
              </button>
            </li>
          ))}
        </ul>
      )}
      <div className="field-row">
        <label>
          Course
          <input
            type="text"
            placeholder="e.g. CSCI 310"
            value={draft}
            onChange={(e) => onDraftChange(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault()
                onAdd()
              }
            }}
          />
        </label>
        <button type="button" className="button-secondary" onClick={onAdd}>
          Add
        </button>
      </div>
    </fieldset>
  )
}
