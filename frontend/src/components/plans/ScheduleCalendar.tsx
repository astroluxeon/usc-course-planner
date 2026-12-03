import type { PlanIssue } from '../../types/PlanCheck'
import type { PlanViewCourse } from '../../types/PlanView'
import type { DayOfWeek, TimeRange } from '../../types/Preferences'
import { WEEKDAYS } from '../../types/Preferences'
import { formatRange, formatTime, shortDay, toMinutes } from '../../utils/timeUtils'

interface ScheduleCalendarProps {
  courses: PlanViewCourse[]
  issues: PlanIssue[]
  unavailableTimes: TimeRange[]
  daysOff: DayOfWeek[]
}

interface Block {
  key: string
  courseId: string
  sectionId: string
  sectionType: string
  requirementType: string | null
  start: string
  end: string
  hasError: boolean
  hasWarning: boolean
}

const PIXELS_PER_MINUTE = 1
const DEFAULT_FIRST_HOUR = 8
const DEFAULT_LAST_HOUR = 17

/**
 * Splits a day's blocks into side-by-side lanes so overlapping (conflicting) sections are all
 * visible. Returns each block's lane and how many lanes its group of overlapping blocks needs.
 */
function layoutLanes(blocks: Block[]): Map<string, { lane: number; lanes: number }> {
  const sorted = [...blocks].sort((a, b) => toMinutes(a.start) - toMinutes(b.start))
  const result = new Map<string, { lane: number; lanes: number }>()
  let group: Block[] = []
  let laneEnds: number[] = []
  let groupEnd = -1

  const closeGroup = () => {
    for (const b of group) result.set(b.key, { lane: result.get(b.key)!.lane, lanes: laneEnds.length })
    group = []
    laneEnds = []
  }

  for (const block of sorted) {
    const start = toMinutes(block.start)
    const end = toMinutes(block.end)
    if (start >= groupEnd) closeGroup()
    let lane = laneEnds.findIndex((laneEnd) => laneEnd <= start)
    if (lane === -1) {
      lane = laneEnds.length
      laneEnds.push(end)
    } else {
      laneEnds[lane] = end
    }
    result.set(block.key, { lane, lanes: 0 })
    group.push(block)
    groupEnd = Math.max(groupEnd, end)
  }
  closeGroup()
  return result
}

/** Sections named in an issue for this day, split by how serious it is. */
function flaggedSections(issues: PlanIssue[], day: DayOfWeek) {
  const errors = new Set<string>()
  const warnings = new Set<string>()
  for (const issue of issues) {
    // Issues without days (unit limits, excluded courses) are shown in the list, not the calendar.
    if (!issue.days.includes(day)) continue
    for (const sectionId of issue.sectionIds) {
      ;(issue.severity === 'ERROR' ? errors : warnings).add(sectionId)
    }
  }
  return { errors, warnings }
}

export default function ScheduleCalendar({ courses, issues, unavailableTimes, daysOff }: ScheduleCalendarProps) {
  // Displays a plan's sections in a weekly calendar, outlining sections that have problems.
  const blocksByDay = new Map<DayOfWeek, Block[]>()
  const tba: string[] = []

  for (const course of courses) {
    for (const section of course.sections) {
      if (section.meetings?.length === 0) tba.push(`${course.courseId} (${section.sectionId})`)
      for (const [index, meeting] of (section.meetings ?? []).entries()) {
        if (!meeting.start || !meeting.end || meeting.days.length === 0) {
          tba.push(`${course.courseId} (${section.sectionId})`)
          continue
        }
        for (const day of meeting.days) {
          const { errors, warnings } = flaggedSections(issues, day)
          const list = blocksByDay.get(day) ?? []
          list.push({
            key: `${section.sectionId}-${day}-${index}`,
            courseId: course.courseId,
            sectionId: section.sectionId,
            sectionType: section.type ?? 'Section',
            requirementType: course.requirementType,
            start: meeting.start,
            end: meeting.end,
            hasError: errors.has(section.sectionId),
            hasWarning: warnings.has(section.sectionId),
          })
          blocksByDay.set(day, list)
        }
      }
    }
  }

  // Weekdays always; weekend columns only if something is scheduled or blocked then.
  const days = [...WEEKDAYS]
  for (const weekend of ['SATURDAY', 'SUNDAY'] as DayOfWeek[]) {
    if (blocksByDay.has(weekend) || daysOff.includes(weekend) || unavailableTimes.some((t) => t.day === weekend)) days.push(weekend)
  }

  const allTimes = [
    ...[...blocksByDay.values()].flat().flatMap((b) => [toMinutes(b.start), toMinutes(b.end)]),
    ...unavailableTimes.filter((t) => days.includes(t.day)).flatMap((t) => [toMinutes(t.start), toMinutes(t.end)]),
  ]
  const firstHour = Math.min(DEFAULT_FIRST_HOUR, ...allTimes.map((m) => Math.floor(m / 60)))
  const lastHour = Math.max(DEFAULT_LAST_HOUR, ...allTimes.map((m) => Math.ceil(m / 60)))
  const dayStart = firstHour * 60
  const height = (lastHour - firstHour) * 60 * PIXELS_PER_MINUTE
  const hours = Array.from({ length: lastHour - firstHour + 1 }, (_, i) => firstHour + i)

  const position = (start: string, end: string) => ({
    top: (toMinutes(start) - dayStart) * PIXELS_PER_MINUTE,
    height: (toMinutes(end) - toMinutes(start)) * PIXELS_PER_MINUTE,
  })

  return (
    <div className="calendar-wrapper">
      <div className="calendar" style={{ gridTemplateColumns: `4rem repeat(${days.length}, minmax(7rem, 1fr))` }}>
        <div className="calendar-corner" />
        {days.map((day) => (
          <div key={day} className="calendar-day-heading">
            {shortDay(day)}
            {daysOff.includes(day) && <span className="calendar-day-off-label">Day off</span>}
          </div>
        ))}

        <div className="calendar-hours" style={{ height }}>
          {hours.map((h) => (
            <span key={h} style={{ top: (h - firstHour) * 60 * PIXELS_PER_MINUTE }}>
              {formatTime(`${h}:00`)}
            </span>
          ))}
        </div>

        {days.map((day) => {
          const dayBlocks = blocksByDay.get(day) ?? []
          const lanes = layoutLanes(dayBlocks)
          return (
            <div
              key={day}
              className={daysOff.includes(day) ? 'calendar-column calendar-column-off' : 'calendar-column'}
              style={{ height }}
            >
              {unavailableTimes
                .filter((t) => t.day === day)
                .map((t) => (
                  <div
                    key={`unavailable-${t.start}`}
                    className="calendar-unavailable"
                    style={position(t.start, t.end)}
                    title={`Unavailable ${formatRange(t.start, t.end)}`}
                  >
                    Unavailable
                  </div>
                ))}
              {dayBlocks.map((b) => {
                const { lane, lanes: laneCount } = lanes.get(b.key)!
                return (
                  <div
                    key={b.key}
                    className={[
                      'calendar-block',
                      `calendar-block-${(b.requirementType ?? 'other').toLowerCase()}`,
                      b.hasError ? 'calendar-block-error' : b.hasWarning ? 'calendar-block-warning' : '',
                    ].join(' ')}
                    style={{
                      ...position(b.start, b.end),
                      left: `calc(${(lane / laneCount) * 100}% + 3px)`,
                      width: `calc(${100 / laneCount}% - 6px)`,
                    }}
                    title={`${b.courseId} ${b.sectionType.toLowerCase()} (${b.sectionId}) ${formatRange(b.start, b.end)}`}
                  >
                    <strong>
                      {b.hasError && <span aria-label="Conflict">⚠ </span>}
                      {b.courseId}
                    </strong>
                    <span>{formatRange(b.start, b.end)}</span>
                    {b.sectionType !== 'LECTURE' && <span>{b.sectionType.toLowerCase()}</span>}
                  </div>
                )
              })}
            </div>
          )
        })}
      </div>
      {tba.length > 0 && <p className="hint">Time to be announced: {tba.join(', ')}</p>}
    </div>
  )
}
