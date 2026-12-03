import { Link } from 'react-router'

export default function NotFoundPage() {
  return (
    <section className="panel">
      <h1>Page not found</h1>
      <p className="muted">Check the link or return to your schedules.</p>
      <Link className="button primary" to="/">My schedules</Link>
    </section>
  )
}
