import { useCallback, useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { getAllTickets } from '../../api/ticketApi.js'

const workflowStatuses = [
  { key: 'NEW', label: 'New Tickets', tone: 'blue' },
  { key: 'PENDING_REVIEW', label: 'Pending Review', tone: 'amber' },
  { key: 'REVIEWED', label: 'Reviewed', tone: 'violet' },
  { key: 'CLASSIFIED', label: 'Classified', tone: 'teal' },
  { key: 'ROUTED', label: 'Routed', tone: 'green' },
]

const departments = [
  'PAYMENT_DEPARTMENT',
  'TECHNICAL_DEPARTMENT',
  'ACCOUNT_DEPARTMENT',
]

function normalized(value) {
  return typeof value === 'string' ? value.trim().toUpperCase() : ''
}

function isValidDate(value) {
  return Boolean(value) && !Number.isNaN(new Date(value).getTime())
}

function sortRecentTickets(tickets) {
  if (!tickets.some((ticket) => isValidDate(ticket.createdAt))) return tickets

  return tickets
    .map((ticket, index) => ({ ticket, index }))
    .sort((left, right) => {
      const leftValid = isValidDate(left.ticket.createdAt)
      const rightValid = isValidDate(right.ticket.createdAt)
      if (leftValid && rightValid) {
        return new Date(right.ticket.createdAt) - new Date(left.ticket.createdAt)
      }
      if (leftValid) return -1
      if (rightValid) return 1
      return left.index - right.index
    })
    .map(({ ticket }) => ticket)
}

function formatDateTime(value) {
  if (!isValidDate(value)) return '—'
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

function getApiError(error) {
  if (error.response) {
    const { status, data } = error.response
    const message = data?.detail || data?.message || data?.title
    if (status >= 500) return message || 'Backend gặp lỗi khi tải danh sách Ticket.'
    return message || `Không tải được Ticket (HTTP ${status}).`
  }
  return 'Không thể kết nối tới Backend. Hãy kiểm tra Backend tại localhost:8080.'
}

export default function DashboardPage() {
  const [tickets, setTickets] = useState(null)
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState('')
  const [updatedAt, setUpdatedAt] = useState(null)

  const loadTickets = useCallback(async (signal) => {
    setIsLoading(true)
    setError('')
    try {
      const result = await getAllTickets({ signal })
      if (!Array.isArray(result)) {
        throw new Error('API_RESPONSE_NOT_LIST')
      }
      setTickets(result)
      setUpdatedAt(new Date())
    } catch (requestError) {
      if (requestError.code === 'ERR_CANCELED') return
      if (requestError.message === 'API_RESPONSE_NOT_LIST') {
        setError('Backend trả về dữ liệu không đúng định dạng danh sách Ticket.')
      } else {
        setError(getApiError(requestError))
      }
    } finally {
      if (signal?.aborted) return
      setIsLoading(false)
    }
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    loadTickets(controller.signal)
    return () => controller.abort()
  }, [loadTickets])

  const metrics = useMemo(() => {
    if (!tickets) return null
    const countStatus = (status) => tickets.filter(
      (ticket) => normalized(ticket.status) === status,
    ).length

    return {
      total: tickets.length,
      statuses: workflowStatuses.map((status) => ({
        ...status,
        count: countStatus(status.key),
      })),
      unclassified: tickets.filter((ticket) => {
        const category = normalized(ticket.category)
        return !category || category === 'UNCATEGORIZED'
      }).length,
      departments: departments
        .map((department) => ({
          name: department,
          count: tickets.filter(
            (ticket) => normalized(ticket.assignedDepartment) === department,
          ).length,
        }))
        .filter((department) => department.count > 0),
      recent: sortRecentTickets(tickets).slice(0, 8),
    }
  }, [tickets])

  return (
    <>
      <div className="page-heading dashboard-heading">
        <div>
          <p className="eyebrow">Overview</p>
          <h1>Dashboard</h1>
          <p className="page-description">Ticket activity and routing overview.</p>
        </div>
        <div className="dashboard-actions">
          <span className="updated-at" aria-live="polite">
            {updatedAt ? `Updated ${formatDateTime(updatedAt)}` : 'Not yet updated'}
          </span>
          <button className="refresh-button" type="button" onClick={() => loadTickets()} disabled={isLoading}>
            <span className={isLoading ? 'refresh-symbol spinning' : 'refresh-symbol'} aria-hidden="true">↻</span>
            {isLoading ? 'Loading…' : 'Refresh'}
          </button>
        </div>
      </div>

      {error && <div className="dashboard-error" role="alert">{error}</div>}

      {isLoading && !tickets && (
        <section className="surface dashboard-state" role="status" aria-live="polite">
          <span className="dashboard-spinner" aria-hidden="true" />
          <span>Loading tickets from Backend…</span>
        </section>
      )}

      {metrics && (
        <div aria-busy={isLoading}>
          <section className="stat-grid" aria-label="Ticket statistics">
            <Link className="stat-card stat-card-link total-card" to="/tickets">
              <span className="stat-label">Total Tickets</span>
              <strong className="stat-value">{metrics.total}</strong>
              <span className="stat-caption">Tickets returned by the API</span>
            </Link>
            {metrics.statuses.map((item) => (
              <Link className={`stat-card stat-card-link tone-${item.tone}`} key={item.key} to={item.key === 'PENDING_REVIEW' ? '/pending-review' : `/tickets?status=${item.key}`}>
                <span className="stat-label">{item.label}</span>
                <strong className="stat-value">{item.count}</strong>
                <span className="stat-caption">Status: {item.key}</span>
              </Link>
            ))}
            <Link className="stat-card stat-card-link tone-gray" to="/tickets?category=UNCATEGORIZED">
              <span className="stat-label">Unclassified</span>
              <strong className="stat-value">{metrics.unclassified}</strong>
              <span className="stat-caption">Category is empty or UNCATEGORIZED</span>
            </Link>
          </section>

          <p className="metrics-note">
            Status cards are separate workflow states. Unclassified is category-based and may overlap with a status count.
          </p>

          <section className="dashboard-section department-section">
            <div className="section-heading">
              <div><h2>Tickets by department</h2><p>Counts use the Backend assignedDepartment field.</p></div>
            </div>
            {metrics.departments.length ? (
              <div className="department-grid">
                {metrics.departments.map((department) => (
                  <article className="department-card" key={department.name}>
                    <span className="department-dot" aria-hidden="true" />
                    <span className="department-name">{department.name}</span>
                    <strong>{department.count}</strong>
                  </article>
                ))}
              </div>
            ) : (
              <div className="department-empty">No tickets are currently assigned to the listed departments.</div>
            )}
          </section>

          <section className="dashboard-section recent-section">
            <div className="section-heading recent-heading">
              <div><h2>Recent Tickets</h2><p>Latest tickets returned by the Backend, sorted by createdAt when valid.</p></div>
              <span className="result-count">{metrics.total} total</span>
            </div>
            {metrics.total === 0 ? (
              <div className="surface dashboard-empty">No tickets were returned by the API.</div>
            ) : (
              <div className="table-scroll">
                <table className="recent-table">
                  <thead><tr><th>Ticket</th><th>Customer</th><th>Category</th><th>Status</th><th>Department</th><th>Created</th><th><span className="sr-only">Details</span></th></tr></thead>
                  <tbody>
                    {metrics.recent.map((ticket, index) => (
                      <tr key={ticket.id ?? ticket.ticketCode ?? `${ticket.createdAt}-${index}`}>
                        <td className="ticket-code-cell">{ticket.ticketCode || '—'}</td>
                        <td>{ticket.customerName || '—'}</td>
                        <td>{ticket.category || '—'}</td>
                        <td><span className={`status-pill status-${normalized(ticket.status).toLowerCase()}`}>{ticket.status || '—'}</span></td>
                        <td>{ticket.assignedDepartment || '—'}</td>
                        <td className="date-cell">{formatDateTime(ticket.createdAt)}</td>
                        <td>{ticket.id !== null && ticket.id !== undefined ? <Link className="detail-link" to={`/tickets/${ticket.id}`}>View</Link> : '—'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
            <p className="pagination-note">The current GET /api/tickets endpoint returns the full list without pagination; the table shows up to 8 recent records.</p>
          </section>
        </div>
      )}
    </>
  )
}
