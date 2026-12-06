import { Navigate, Route, Routes } from 'react-router-dom'
import AppLayout from './components/layout/AppLayout.jsx'
import DashboardPage from './pages/Dashboard/DashboardPage.jsx'
import TicketsPage from './pages/Tickets/TicketsPage.jsx'
import PendingReviewPage from './pages/PendingReview/PendingReviewPage.jsx'
import TicketDetailPage from './pages/TicketDetail/TicketDetailPage.jsx'

export default function App() {
  return <Routes><Route element={<AppLayout />}><Route index element={<DashboardPage />} /><Route path="tickets" element={<TicketsPage />} /><Route path="tickets/:id" element={<TicketDetailPage />} /><Route path="pending-review" element={<PendingReviewPage />} /><Route path="ticket-detail" element={<TicketDetailPage />} /><Route path="*" element={<Navigate to="/" replace />} /></Route></Routes>
}
