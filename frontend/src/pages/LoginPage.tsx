import LoginForm from '../components/auth/LoginForm'
import { Link } from 'react-router'

export default function LoginPage() {
  // Provides the login screen.
  return (
    <>
      <h1>Log in</h1>
      <LoginForm />
      <Link to="/register">Create an account</Link>
    </>
  )
}
