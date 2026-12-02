interface LoadingIndicatorProps {
  label?: string
}

export default function LoadingIndicator({ label = 'Loading…' }: LoadingIndicatorProps) {
  // Displays feedback while an operation is in progress.
  return (
    <p className="loading-indicator" role="status">
      {label}
    </p>
  )
}
