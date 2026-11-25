import { BrowserRouter } from 'react-router'
import { AuthProvider } from './context/AuthContext'
import { PlannerProvider } from './context/PlannerContext'
import AppRoutes from './routes/AppRoutes'

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <PlannerProvider>
          <AppRoutes />
        </PlannerProvider>
      </AuthProvider>
    </BrowserRouter>
  )
}
