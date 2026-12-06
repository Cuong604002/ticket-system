import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { getPendingReviewTickets } from '../../api/ticketApi.js'

function formatDateTime(value) {
  if (!value || Number.isNaN(new Date(value).getTime())) return '—'
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

function formatMatchScore(value) {
  return typeof value === 'number' && Number.isFinite(value) ? value.toFixed(2) : '—'
}

function getApiError(error) {
  if (!error.response) {
    return 'Không thể kết nối tới Backend. Hãy kiểm tra Backend tại localhost:8080.'
  }
  const { status, data } = error.response
  const message = data?.detail || data?.message || data?.title
  if (status >= 500) return message || 'Backend gặp lỗi khi tải hàng đợi Review.'
  return message || `Không tải được hàng đợi Review (HTTP ${status}).`
}

export default function PendingReviewPage() {
  const [tickets, setTickets] = useState(null)
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState('')

  const loadTickets = useCallback(async (signal) => {
    setIsLoading(true)
    setError('')
    try {
      const result = await getPendingReviewTickets({ signal })
      if (!Array.isArray(result)) throw new Error('API_RESPONSE_NOT_LIST')
      setTickets(result)
    } catch (requestError) {
      if (requestError.code === 'ERR_CANCELED') return
      setError(requestError.message === 'API_RESPONSE_NOT_LIST'
        ? 'Backend trả về dữ liệu hàng đợi không đúng định dạng danh sách.'
        : getApiError(requestError))
    } finally {
      if (!signal?.aborted) setIsLoading(false)
    }
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    loadTickets(controller.signal)
    return () => controller.abort()
  }, [loadTickets])

  return (
    <>
      <div className="page-heading">
        <div>
          <p className="eyebrow">Review queue</p>
          <h1>Pending Review</h1>
          <p className="page-description">Requests awaiting a manual classification decision.</p>
        </div>
        <button className="refresh-button" type="button" onClick={() => loadTickets()} disabled={isLoading}>
          <span className={isLoading ? 'refresh-symbol spinning' : 'refresh-symbol'} aria-hidden="true">↻</span>
          {isLoading ? 'Loading…' : 'Refresh'}
        </button>
      </div>

      <section className="recent-section pending-review-section" aria-label="Tickets awaiting review" aria-busy={isLoading}>
        <div className="section-heading">
          <div><h2>Tickets awaiting review</h2><p>Data from GET /api/tickets/pending-review.</p></div>
          {tickets && <span className="result-count">{tickets.length} tickets</span>}
        </div>

        {error && <div className="management-error" role="alert">{error}</div>}
        {isLoading && !tickets && <div className="management-state" role="status" aria-live="polite"><span className="dashboard-spinner" aria-hidden="true" />Loading review queue…</div>}
        {!isLoading && !error && tickets?.length === 0 && (
          <div className="management-state empty-management">
            <strong>No Tickets are awaiting review</strong>
            <span>The Backend returned an empty Pending Review list.</span>
          </div>
        )}

        {tickets?.length > 0 && (
          <div className="table-scroll">
            <table className="recent-table pending-review-table">
              <thead><tr><th>Ticket Code</th><th>Customer Name</th><th>Content</th><th>Category</th><th>Match Score</th><th>Created At</th><th><span className="sr-only">Details</span></th></tr></thead>
              <tbody>
                {tickets.map((ticket, index) => (
                  <tr key={ticket.id ?? ticket.ticketCode ?? index}>
                    <td className="ticket-code-cell">{ticket.ticketCode || '—'}</td>
                    <td>{ticket.customerName || '—'}</td>
                    <td className="pending-content-cell">{ticket.content || '—'}</td>
                    <td>{ticket.category || '—'}</td>
                    <td>{formatMatchScore(ticket.matchScore)}</td>
                    <td className="date-cell">{formatDateTime(ticket.createdAt)}</td>
                    <td>{ticket.id !== null && ticket.id !== undefined
                      ? <Link className="detail-link" to={`/tickets/${ticket.id}`}>Open detail</Link>
                      : '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </>
  )
}
