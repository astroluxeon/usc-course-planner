import type { PlanIssue } from '../../types/PlanCheck'

interface PlanIssueListProps {
  issues: PlanIssue[]
}

export default function PlanIssueList({ issues }: PlanIssueListProps) {
  // Lists conflicts (errors) and preference warnings for the plan, errors first.
  if (issues.length === 0) return null
  return (
    <section className="card" aria-labelledby="plan-issues-heading">
      <h2 id="plan-issues-heading">Things to fix</h2>
      <ul className="issue-list">
        {issues.map((issue, i) => (
          <li key={`${issue.kind}-${i}`} className={issue.severity === 'ERROR' ? 'issue issue-error' : 'issue issue-warning'}>
            <span className="issue-label">{issue.severity === 'ERROR' ? 'Conflict' : 'Warning'}</span>
            {issue.message}
          </li>
        ))}
      </ul>
    </section>
  )
}
