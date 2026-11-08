import RegisterForm from '../components/auth/RegisterForm'
import { Link } from 'react-router'

export default function RegisterPage() {
  // Provides the account registration screen.
  return (
    <>
      <h1>Register</h1>
      <RegisterForm />
      <Link to="/login">Already have an account? Log in</Link>
    </>
  )
}
