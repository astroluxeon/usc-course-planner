import { Link } from 'react-router'
import type { SavedPlan } from '../../types/Plan'
import { termLabel } from '../../utils/termUtils'

export default function PlanCard({ plan }: { plan: SavedPlan }) {
  return (
    <li className="panel form-stack">
      <h3><Link className="heading-link" to={`/plans/${plan.id}`}>{plan.name}</Link></h3>
      <p className="muted">{termLabel(plan)} · {plan.totalUnits} units · {plan.sections.length} sections</p>
      {plan.needsReview && <p className="notice">Catalog changes need review</p>}
      {!plan.check.valid && <p className="summary-error">Schedule has conflicts</p>}
    </li>
  )
}
