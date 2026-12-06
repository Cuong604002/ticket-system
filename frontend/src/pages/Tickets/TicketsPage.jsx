import { useCallback, useEffect, useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { getAllTickets } from '../../api/ticketApi.js'
import CreateTicketForm from './CreateTicketForm.jsx'

const statusOptions = ['NEW', 'CLASSIFIED', 'PENDING_REVIEW', 'REVIEWED', 'ROUTED']
const departmentOptions = [
  'PAYMENT_DEPARTMENT',
  'TECHNICAL_DEPARTMENT',
  'ACCOUNT_DEPARTMENT',
]

function normalize(value) {
  return typeof value === 'string' ? value.trim().toUpperCase() : ''
}

function formatDateTime(value) {
  if (!value || Number.isNaN(new Date(value).getTime())) return '—'
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

function getApiError(error) {
  if (!error.response) {
    return 'Không thể kết nối tới Backend. Hãy kiểm tra Backend tại localhost:8080.'
  }
  const { status, data } = error.response
  const message = data?.detail || data?.message || data?.title
  if (status >= 500) return message || 'Backend gặp lỗi khi tải danh sách Ticket.'
  return message || `Không tải được Ticket (HTTP ${status}).`
}

function formatMatchScore(value) {
  if (typeof value !== 'number' || !Number.isFinite(value)) return '—'
  return value.toFixed(2)
}

export default function TicketsPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const [tickets, setTickets] = useState(null)
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState('')
  const [search, setSearch] = useState('')
  const requestedStatus = searchParams.get('status')
  const statusFilter = statusOptions.includes(requestedStatus) ? requestedStatus : 'ALL'
  const categoryFilter = searchParams.get('category') === 'UNCATEGORIZED' ? 'UNCATEGORIZED' : ''
  const [departmentFilter, setDepartmentFilter] = useState('ALL')

  const loadTickets = useCallback(async (signal) => {
    setIsLoading(true)
    setError('')
    try {
      const result = await getAllTickets({ signal })
      if (!Array.isArray(result)) {
        throw new Error('API_RESPONSE_NOT_LIST')
      }
      setTickets(result)
    } catch (requestError) {
      if (requestError.code === 'ERR_CANCELED') return
      setError(requestError.message === 'API_RESPONSE_NOT_LIST'
        ? 'Backend trả về dữ liệu không đúng định dạng danh sách Ticket.'
        : getApiError(requestError))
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

  const visibleTickets = useMemo(() => {
    if (!tickets) return []
    const query = search.trim().toLocaleLowerCase()
    return tickets.filter((ticket) => {
      const matchesSearch = !query
        || String(ticket.ticketCode ?? '').toLocaleLowerCase().includes(query)
        || String(ticket.customerName ?? '').toLocaleLowerCase().includes(query)
      const matchesStatus = statusFilter === 'ALL'
        || normalize(ticket.status) === statusFilter
      const category = normalize(ticket.category)
      const matchesCategory = !categoryFilter
        || !category
        || category === categoryFilter
      const matchesDepartment = departmentFilter === 'ALL'
        || normalize(ticket.assignedDepartment) === departmentFilter
      return matchesSearch && matchesStatus && matchesCategory && matchesDepartment
    })
  }, [tickets, search, statusFilter, categoryFilter, departmentFilter])

  const isFiltered = Boolean(search.trim())
    || statusFilter !== 'ALL'
    || Boolean(categoryFilter)
    || departmentFilter !== 'ALL'

  function handleStatusChange(value) {
    setSearchParams((current) => {
      const next = new URLSearchParams(current)
      if (value === 'ALL') next.delete('status')
      else next.set('status', value)
      next.delete('category')
      return next
    })
  }

  function clearCategoryFilter() {
    setSearchParams((current) => {
      const next = new URLSearchParams(current)
      next.delete('category')
      return next
    })
  }

  return (
    <>
      <div className="page-heading">
        <div>
          <p className="eyebrow">Workspace</p>
          <h1>Ticket Management</h1>
          <p className="page-description">Search, filter and review customer requests.</p>
        </div>
        <button className="refresh-button" type="button" onClick={() => loadTickets()} disabled={isLoading}>
          <span className={isLoading ? 'refresh-symbol spinning' : 'refresh-symbol'} aria-hidden="true">↻</span>
          {isLoading ? 'Loading…' : 'Refresh'}
        </button>
      </div>

      <section className="management-section" aria-labelledby="ticket-list-title" aria-busy={isLoading}>
        <div className="management-heading">
          <div>
            <h2 id="ticket-list-title">All Tickets</h2>
            <p>Showing the list returned by GET /api/tickets.</p>
          </div>
          {tickets && <span className="result-count">{visibleTickets.length} of {tickets.length}</span>}
        </div>

        <div className="management-filters">
          <label className="search-control">
            <span className="sr-only">Search by Ticket Code or Customer Name</span>
            <span className="search-glyph" aria-hidden="true">⌕</span>
            <input
              type="search"
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              placeholder="Search ticket code or customer"
              aria-label="Search by Ticket Code or Customer Name"
            />
          </label>
          <label className="filter-control">
            <span>Status</span>
            <select value={statusFilter} onChange={(event) => handleStatusChange(event.target.value)} aria-label="Filter by status">
              <option value="ALL">All statuses</option>
              {statusOptions.map((status) => <option key={status} value={status}>{status}</option>)}
            </select>
          </label>
          <label className="filter-control department-filter">
            <span>Department</span>
            <select value={departmentFilter} onChange={(event) => setDepartmentFilter(event.target.value)} aria-label="Filter by department">
              <option value="ALL">All departments</option>
              {departmentOptions.map((department) => <option key={department} value={department}>{department}</option>)}
            </select>
          </label>
        </div>

        {categoryFilter && <div className="active-filter-note">Showing unclassified tickets (empty category or UNCATEGORIZED). <button type="button" className="clear-filter-button" onClick={clearCategoryFilter}>Clear filter</button></div>}

        {error && <div className="management-error" role="alert">{error}</div>}

        {isLoading && !tickets && (
          <div className="management-state" role="status" aria-live="polite">
            <span className="dashboard-spinner" aria-hidden="true" />Loading tickets…
          </div>
        )}

        {!isLoading && tickets?.length === 0 && (
          <div className="management-state empty-management">
            <strong>No tickets yet</strong>
            <span>The Backend returned an empty ticket list.</span>
          </div>
        )}

        {!isLoading && tickets?.length > 0 && visibleTickets.length === 0 && (
          <div className="management-state empty-management">
            <strong>No matching tickets</strong>
            <span>{isFiltered ? 'Try another search term or change the selected filters.' : 'No tickets match the current view.'}</span>
          </div>
        )}

        {visibleTickets.length > 0 && (
          <div className="table-scroll management-table-wrap">
            <table className="recent-table management-table">
              <thead>
                <tr>
                  <th>Ticket Code</th>
                  <th>Customer Name</th>
                  <th>Category</th>
                  <th>Match Score</th>
                  <th>Status</th>
                  <th>Assigned Department</th>
                  <th>Created At</th>
                </tr>
              </thead>
              <tbody>
                {visibleTickets.map((ticket, index) => {
                  const ticketKey = ticket.id ?? ticket.ticketCode ?? index
                  return (
                    <tr key={ticketKey}>
                      <td className="ticket-code-cell">
                        {ticket.id !== null && ticket.id !== undefined ? (
                          <Link
                            className="ticket-row-link"
                            to={`/tickets/${ticket.id}`}
                            aria-label={`Open details for ${ticket.ticketCode || `ticket ${ticket.id}`}`}
                          >
                            {ticket.ticketCode || '—'}
                          </Link>
                        ) : (
                          ticket.ticketCode || '—'
                        )}
                      </td>
                      <td>{ticket.customerName || '—'}</td>
                      <td>{ticket.category || '—'}</td>
                      <td>{formatMatchScore(ticket.matchScore)}</td>
                      <td><span className={`status-pill status-${normalize(ticket.status).toLowerCase()}`}>{ticket.status || '—'}</span></td>
                      <td>{ticket.assignedDepartment || '—'}</td>
                      <td className="date-cell">{formatDateTime(ticket.createdAt)}</td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
        <p className="pagination-note">The Backend currently returns the full list without pagination; search and filters run in this Frontend.</p>
      </section>

      <section className="create-ticket-section" aria-label="Create a ticket">
        <CreateTicketForm />
      </section>
    </>
  )
}
