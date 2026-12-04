import { useId, useRef, useState } from 'react'
import type { KeyboardEvent, PointerEvent } from 'react'
import { ALL_DAYS } from '../../types/Preferences'
import type { DayOfWeek, TimeRange } from '../../types/Preferences'
import { dayName, formatRange, formatTime, shortDay, toMinutes } from '../../utils/timeUtils'
import './UnavailableTimesCalendar.css'

const SLOT_MINUTES = 30
const DEFAULT_START = 8 * 60
const DEFAULT_END = 18 * 60
const DAY_END = 24 * 60

interface Slot {
  day: DayOfWeek
  start: number
}

interface Selection {
  slot: Slot
  endSlot: number
  removing: boolean
  pointerId: number
}

interface UnavailableTimesCalendarProps {
  ranges: TimeRange[]
  onChange: (ranges: TimeRange[]) => void
}

function timeAt(minute: number) {
  // The API stores same-day times, with 23:59 as the latest minute it accepts.
  const withinDay = Math.min(minute, DAY_END - 1)
  const hours = String(Math.floor(withinDay / 60)).padStart(2, '0')
  const minutes = String(withinDay % 60).padStart(2, '0')
  return `${hours}:${minutes}`
}

function selectedRange({ day, start }: Slot, endSlot: number): TimeRange {
  return { day, start: timeAt(Math.min(start, endSlot)), end: timeAt(Math.max(start, endSlot) + SLOT_MINUTES) }
}

function overlaps(a: TimeRange, b: TimeRange) {
  return a.start < b.end && b.start < a.end
}

function editRanges(ranges: TimeRange[], edit: TimeRange, removing: boolean) {
  const otherDays = ranges.filter((range) => range.day !== edit.day)
  const dayRanges = ranges.filter((range) => range.day === edit.day)
  if (removing) {
    const remaining = dayRanges.flatMap((range) => {
      if (!overlaps(range, edit)) return [range]
      const pieces: TimeRange[] = []
      if (range.start < edit.start) pieces.push({ ...range, end: edit.start })
      if (range.end > edit.end) pieces.push({ ...range, start: edit.end })
      return pieces
    })
    return [...otherDays, ...remaining]
  }

  const merged: TimeRange[] = []
  for (const range of [...dayRanges, edit].sort((a, b) => a.start.localeCompare(b.start))) {
    const last = merged[merged.length - 1]
    if (last && range.start <= last.end) {
      if (range.end > last.end) merged[merged.length - 1] = { ...last, end: range.end }
    } else {
      merged.push(range)
    }
  }
  return [...otherDays, ...merged]
}

export default function UnavailableTimesCalendar({ ranges, onChange }: UnavailableTimesCalendarProps) {
  const [showAllHours, setShowAllHours] = useState(false)
  const [active, setActive] = useState<Slot>({ day: 'MONDAY', start: DEFAULT_START })
  const [selection, setSelection] = useState<Selection | null>(null)
  const calendarRef = useRef<HTMLDivElement>(null)
  const helpId = useId()
  const visibleStart = showAllHours
    ? 0
    : Math.min(DEFAULT_START, ...ranges.map((range) => Math.floor(toMinutes(range.start) / 60) * 60))
  const visibleEnd = showAllHours
    ? DAY_END
    : Math.max(DEFAULT_END, ...ranges.map((range) => Math.ceil(toMinutes(range.end) / 60) * 60))
  const slotCount = (visibleEnd - visibleStart) / SLOT_MINUTES
  const slots = Array.from({ length: slotCount }, (_, index) => visibleStart + index * SLOT_MINUTES)
  const focusStart = Math.max(visibleStart, Math.min(visibleEnd - SLOT_MINUTES, active.start))

  function position(range: TimeRange) {
    const duration = visibleEnd - visibleStart
    return {
      top: `${100 * (toMinutes(range.start) - visibleStart) / duration}%`,
      height: `${100 * (toMinutes(range.end) - toMinutes(range.start)) / duration}%`,
    }
  }

  function moveFocus(event: KeyboardEvent<HTMLButtonElement>, slot: Slot) {
    let dayIndex = ALL_DAYS.indexOf(slot.day)
    let start = slot.start
    switch (event.key) {
      case 'ArrowUp': start -= SLOT_MINUTES; break
      case 'ArrowDown': start += SLOT_MINUTES; break
      case 'ArrowLeft': dayIndex -= 1; break
      case 'ArrowRight': dayIndex += 1; break
      case 'Home': start = visibleStart; break
      case 'End': start = visibleEnd - SLOT_MINUTES; break
      default: return
    }
    event.preventDefault()
    const day = ALL_DAYS[dayIndex]
    calendarRef.current?.querySelector<HTMLButtonElement>(`[data-day="${day}"][data-start="${start}"]`)?.focus()
  }

  function startSelection(event: PointerEvent<HTMLButtonElement>, slot: Slot, removing: boolean) {
    if (event.pointerType !== 'mouse' || event.button !== 0) return
    // Capture on the column so mouse clicks commit through pointerup. Touch and keyboard
    // still use the button's native click, leaving touch scrolling available.
    event.currentTarget.parentElement?.setPointerCapture(event.pointerId)
    setSelection({ slot, endSlot: slot.start, removing, pointerId: event.pointerId })
  }

  function slotAtPointer(event: PointerEvent<HTMLDivElement>) {
    const { top, height } = event.currentTarget.getBoundingClientRect()
    const index = Math.floor((event.clientY - top) * slotCount / height)
    return visibleStart + Math.max(0, Math.min(slotCount - 1, index)) * SLOT_MINUTES
  }

  return (
    <>
      <div className="availability-calendar-toolbar">
        <p id={helpId} className="hint">
          Select a time to block or clear it every week. Drag to select a range, or use the arrow keys and Space.
        </p>
        <button
          type="button"
          className="text-button"
          aria-expanded={showAllHours}
          onClick={() => setShowAllHours(!showAllHours)}
        >
          {showAllHours ? 'Show daytime hours' : 'Show all hours'}
        </button>
      </div>
      <div className="calendar-wrapper availability-calendar-wrapper">
        <div className="calendar availability-calendar" ref={calendarRef} role="group" aria-label="Weekly availability" aria-describedby={helpId}>
          <div className="calendar-corner" />
          {ALL_DAYS.map((day) => <div key={day} className="calendar-day-heading">{shortDay(day)}</div>)}
          <div className="availability-calendar-hours" aria-hidden="true">
            {slots.map((start) => <div key={start}>{start % 60 === 0 && formatTime(timeAt(start))}</div>)}
          </div>
          {ALL_DAYS.map((day) => {
            const dayRanges = ranges.filter((range) => range.day === day)
            const drag = selection?.slot.day === day ? selection : null
            const preview = drag && selectedRange(drag.slot, drag.endSlot)
            return (
              <div
                key={day}
                className="availability-calendar-column"
                onPointerMove={(event) => {
                  if (drag?.pointerId !== event.pointerId) return
                  const endSlot = slotAtPointer(event)
                  if (endSlot !== drag.endSlot) setSelection({ ...drag, endSlot })
                }}
                onPointerUp={(event) => {
                  if (drag?.pointerId !== event.pointerId) return
                  onChange(editRanges(ranges, selectedRange(drag.slot, slotAtPointer(event)), drag.removing))
                  setSelection(null)
                }}
                onLostPointerCapture={() => setSelection(null)}
              >
                {slots.map((start) => {
                  const slot = { day, start }
                  const range = selectedRange(slot, start)
                  const overlapping = dayRanges.filter((saved) => overlaps(saved, range))
                  const blocked = overlapping.length > 0
                  const fullyBlocked = overlapping.some((saved) => saved.start <= range.start && saved.end >= range.end)
                  const savedTimes = overlapping.map((saved) => formatRange(saved.start, saved.end)).join(', ')
                  const label = `${dayName(day)}, ${formatRange(range.start, range.end)}`
                  return (
                    <button
                      key={start}
                      type="button"
                      className="availability-calendar-slot"
                      data-day={day}
                      data-start={start}
                      tabIndex={active.day === day && focusStart === start ? 0 : -1}
                      aria-label={blocked && !fullyBlocked ? `${label}. Blocked time: ${savedTimes}` : label}
                      aria-pressed={fullyBlocked || (blocked ? 'mixed' : false)}
                      title={blocked ? `Unavailable ${savedTimes}` : label}
                      onFocus={() => setActive(slot)}
                      onKeyDown={(event) => moveFocus(event, slot)}
                      onPointerDown={(event) => startSelection(event, slot, blocked)}
                      onClick={() => onChange(editRanges(ranges, range, blocked))}
                    />
                  )
                })}
                {dayRanges.map((range, index) => (
                  <div
                    key={`${range.start}-${range.end}-${index}`}
                    className="availability-calendar-block"
                    style={position(range)}
                    aria-hidden="true"
                  >
                    {formatRange(range.start, range.end)}
                  </div>
                ))}
                {preview && drag.endSlot !== drag.slot.start && (
                  <div
                    className={drag.removing ? 'availability-calendar-preview is-removing' : 'availability-calendar-preview'}
                    style={position(preview)}
                    aria-hidden="true"
                  />
                )}
              </div>
            )
          })}
        </div>
      </div>
    </>
  )
}
