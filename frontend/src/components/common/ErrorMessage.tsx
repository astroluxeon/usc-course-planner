interface ErrorMessageProps {
  message: string | null
}

export default function ErrorMessage({ message }: ErrorMessageProps) {
  // Displays an error message to the user.
  if (!message) return null
  return (
    <p className="error-message" role="alert">
      {message}
    </p>
  )
}
