import { Link } from 'react-router'

export default function NotFoundPage() {
  // Provides a fallback screen for unknown URLs.
  return (
    <>
      <h1>Page not found</h1>
      <Link to="/">Return home</Link>
    </>
  )
}
