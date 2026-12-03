import type { SavedPlan } from '../../types/Plan'
import PlanCard from './PlanCard'

export default function SavedPlanList({ plans }: { plans: SavedPlan[] }) {
  if (plans.length === 0) return null
  return <ul className="saved-plans">{plans.map(plan => <PlanCard key={plan.id} plan={plan} />)}</ul>
}
