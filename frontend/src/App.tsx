import { BrowserRouter } from 'react-router'
import AppRoutes from './routes/AppRoutes'

export default function App() {
  // Provides routing for the course planner frontend.
  return (
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  )
}
