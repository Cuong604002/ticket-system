import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  classifyTicket,
  getTicketById,
  getTicketHistory,
  routeTicket,
  reviewTicket,
  updateTicketStatus,
} from '../../api/ticketApi.js'

const categories = ['PAYMENT', 'TECHNICAL', 'ACCOUNT']
const routableCategories = new Set(categories)
const emptyReview = { category: '', reviewerName: '', note: '' }
const lifecycleChangedBy = 'Nguyen Van A'

function formatDateTime(value) {
  if (!value || Number.isNaN(new Date(value).getTime())) return '—'
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

function formatMatchScore(value) {
  return typeof value === 'number' && Number.isFinite(value)
    ? value.toFixed(2)
    : '—'
}

function apiErrorMessage(error, action) {
  if (!error.response) {
    return 'Không thể kết nối tới Backend. Hãy kiểm tra Backend tại localhost:8080.'
  }
  const { status, data } = error.response
  const message = data?.detail || data?.message || data?.title
  if (status === 400 || status === 422) {
    return message || `Backend từ chối dữ liệu ${action}. Vui lòng kiểm tra lại thông tin.`
  }
  if (status === 404) return message || 'Không tìm thấy Ticket này.'
  if (status === 409) return message || 'Ticket chưa ở trạng thái phù hợp cho thao tác này.'
  if (status >= 500) return message || `Backend gặp lỗi khi thực hiện ${action}.`
  return message || `Không thể thực hiện ${action} (HTTP ${status}).`
}

export default function TicketDetailPage() {
  const { id } = useParams()
  const [ticket, setTicket] = useState(null)
  const [ticketLoading, setTicketLoading] = useState(Boolean(id))
  const [ticketError, setTicketError] = useState('')
  const [history, setHistory] = useState(null)
  const [historyLoading, setHistoryLoading] = useState(Boolean(id))
  const [historyError, setHistoryError] = useState('')
  const [reviewForm, setReviewForm] = useState(emptyReview)
  const [statusNote, setStatusNote] = useState('')
  const [busyAction, setBusyAction] = useState('')
  const [actionError, setActionError] = useState('')
  const [actionNotice, setActionNotice] = useState('')

  const loadTicket = useCallback(async (signal) => {
    if (!id) {
      setTicket(null)
      setTicketLoading(false)
      setTicketError('')
      return null
    }
    if (!/^\d+$/.test(id)) {
      setTicket(null)
      setTicketLoading(false)
      setTicketError('Ticket ID trong URL không hợp lệ.')
      return null
    }

    setTicketLoading(true)
    setTicketError('')
    try {
      const result = await getTicketById(id, { signal })
      setTicket(result)
      return result
    } catch (error) {
      if (error.code === 'ERR_CANCELED') return null
      setTicketError(apiErrorMessage(error, 'tải Ticket'))
      return null
    } finally {
      if (!signal?.aborted) setTicketLoading(false)
    }
  }, [id])

  const loadHistory = useCallback(async (signal) => {
    if (!id || !/^\d+$/.test(id)) {
      setHistory(null)
      setHistoryLoading(false)
      setHistoryError('')
      return null
    }

    setHistoryLoading(true)
    setHistoryError('')
    try {
      const result = await getTicketHistory(id, { signal })
      if (!Array.isArray(result)) throw new Error('API_RESPONSE_NOT_LIST')
      setHistory(result)
      return result
    } catch (error) {
      if (error.code === 'ERR_CANCELED') return null
      setHistoryError(error.message === 'API_RESPONSE_NOT_LIST'
        ? 'Backend trả về dữ liệu Audit History không đúng định dạng.'
        : apiErrorMessage(error, 'tải Audit History'))
      return null
    } finally {
      if (!signal?.aborted) setHistoryLoading(false)
    }
  }, [id])

  useEffect(() => {
    const controller = new AbortController()
    setTicket(null)
    setHistory(null)
    setTicketError('')
    setHistoryError('')
    setStatusNote('')
    setBusyAction('')
    setActionError('')
    setActionNotice('')
    loadTicket(controller.signal)
    loadHistory(controller.signal)
    return () => controller.abort()
  }, [loadTicket, loadHistory])

  function beginAction() {
    setActionError('')
    setActionNotice('')
  }

  async function handleClassify() {
    if (busyAction || !ticket) return
    beginAction()
    setBusyAction('classify')
    try {
      const updatedTicket = await classifyTicket(id)
      setTicket(updatedTicket)
      await loadTicket()
      setActionNotice('Ticket classification completed.')
    } catch (error) {
      setActionError(apiErrorMessage(error, 'Classify'))
    } finally {
      setBusyAction('')
    }
  }

  async function handleReviewSubmit(event) {
    event.preventDefault()
    if (busyAction || ticket?.status !== 'PENDING_REVIEW') return
    beginAction()
    setBusyAction('review')
    try {
      const updatedTicket = await reviewTicket(id, {
        category: reviewForm.category,
        reviewerName: reviewForm.reviewerName.trim(),
        note: reviewForm.note.trim(),
      })
      setTicket(updatedTicket)
      setReviewForm(emptyReview)
      await Promise.all([loadTicket(), loadHistory()])
      setActionNotice('Manual review completed.')
    } catch (error) {
      setActionError(apiErrorMessage(error, 'Manual Review'))
    } finally {
      setBusyAction('')
    }
  }

  async function handleRoute() {
    const canRoute = ticket
      && ['CLASSIFIED', 'REVIEWED'].includes(ticket.status)
      && routableCategories.has(ticket.category)
    if (busyAction || !canRoute) return
    beginAction()
    setBusyAction('route')
    try {
      const updatedTicket = await routeTicket(id)
      setTicket(updatedTicket)
      await loadTicket()
      setActionNotice('Ticket routed successfully.')
    } catch (error) {
      setActionError(apiErrorMessage(error, 'Auto Routing'))
    } finally {
      setBusyAction('')
    }
  }

  async function handleStatusUpdate() {
    const nextStatus = ticket?.status === 'ROUTED'
      ? 'IN_PROGRESS'
      : ticket?.status === 'IN_PROGRESS'
        ? 'COMPLETED'
        : null
    if (busyAction || !nextStatus) return

    const defaultNote = nextStatus === 'IN_PROGRESS'
      ? 'Bắt đầu xử lý Ticket.'
      : 'Hoàn thành Ticket.'

    beginAction()
    setBusyAction('status')
    try {
      const updatedTicket = await updateTicketStatus(id, {
        status: nextStatus,
        changedBy: lifecycleChangedBy,
        note: statusNote.trim() || defaultNote,
      })
      setTicket(updatedTicket)
      setStatusNote('')
      await Promise.all([loadTicket(), loadHistory()])
      setActionNotice(nextStatus === 'IN_PROGRESS'
        ? 'Ticket đã được chuyển sang IN_PROGRESS.'
        : 'Ticket đã được chuyển sang COMPLETED.')
    } catch (error) {
      setActionError(apiErrorMessage(error, 'cập nhật trạng thái'))
    } finally {
      setBusyAction('')
    }
  }

  const canRoute = ticket
    && ['CLASSIFIED', 'REVIEWED'].includes(ticket.status)
    && routableCategories.has(ticket.category)

  return (
    <>
      <div className="page-heading">
        <div>
          <p className="eyebrow">Ticket workspace</p>
          <h1>Ticket Detail</h1>
          <p className="page-description">Review ticket information, classification and routing history.</p>
        </div>
        <Link className="back-link" to="/tickets">← All Tickets</Link>
      </div>

      {!id ? (
        <section className="surface empty-state detail-empty-state">
          <div className="empty-state-inner">
            <h2>No Ticket selected</h2>
            <p>Choose a Ticket from the management list to open its details.</p>
            <Link className="submit-button detail-empty-link" to="/tickets">Go to Ticket Management</Link>
          </div>
        </section>
      ) : ticketLoading && !ticket ? (
        <section className="surface detail-loading" role="status" aria-live="polite">
          <span className="dashboard-spinner" aria-hidden="true" />Loading Ticket…
        </section>
      ) : ticketError && !ticket ? (
        <section className="surface detail-error-state" role="alert">
          <p>{ticketError}</p>
          <button className="refresh-button" type="button" onClick={() => loadTicket()}>Retry</button>
        </section>
      ) : ticket ? (
        <div className="ticket-detail-page" aria-busy={ticketLoading || Boolean(busyAction)}>
          {ticketError && <div className="management-error" role="alert">{ticketError}</div>}
          {actionError && <div className="management-error" role="alert">{actionError}</div>}
          {actionNotice && <div className="detail-success-notice" role="status">{actionNotice}</div>}

          <section className="surface detail-card">
            <div className="ticket-detail-title">
              <div><p className="eyebrow">Ticket Code</p><h2>{ticket.ticketCode || '—'}</h2></div>
              <span className={`status-pill status-${String(ticket.status || '').toLowerCase()}`}>{ticket.status || '—'}</span>
            </div>
            <dl className="ticket-detail-grid">
              <div><dt>Customer Name</dt><dd>{ticket.customerName || '—'}</dd></div>
              <div><dt>Category</dt><dd>{ticket.category || '—'}</dd></div>
              <div><dt>Match Score</dt><dd>{formatMatchScore(ticket.matchScore)}</dd></div>
              <div><dt>Assigned Department</dt><dd>{ticket.assignedDepartment || '—'}</dd></div>
              <div><dt>Created At</dt><dd>{formatDateTime(ticket.createdAt)}</dd></div>
              {ticket.routedAt && <div><dt>Routed At</dt><dd>{formatDateTime(ticket.routedAt)}</dd></div>}
              <div className="ticket-content-detail"><dt>Content</dt><dd>{ticket.content || '—'}</dd></div>
            </dl>
            {ticketLoading && <p className="inline-loading">Refreshing Ticket data…</p>}
          </section>

          <section className="surface workflow-card" aria-labelledby="workflow-title">
            <div className="workflow-heading"><div><p className="eyebrow">Available operations</p><h2 id="workflow-title">Ticket workflow</h2></div></div>
            <div className="workflow-actions">
              <div className="workflow-action-item">
                <div><strong>Classify</strong><p>Run the Backend keyword classification.</p></div>
                <button className="refresh-button action-button" type="button" onClick={handleClassify} disabled={Boolean(busyAction) || ticketLoading}>
                  {busyAction === 'classify' ? 'Classifying…' : 'Classify'}
                </button>
              </div>

              <div className="workflow-action-item route-action-item">
                <div><strong>Auto Routing</strong><p>Available for CLASSIFIED or REVIEWED tickets with a routable category.</p></div>
                <button className="refresh-button action-button" type="button" onClick={handleRoute} disabled={!canRoute || Boolean(busyAction) || ticketLoading}>
                  {busyAction === 'route' ? 'Routing…' : 'Route Ticket'}
                </button>
              </div>
            </div>

            {['ROUTED', 'IN_PROGRESS'].includes(ticket.status) && (
              <div className="lifecycle-status-panel">
                <div className="lifecycle-status-copy">
                  <strong>{ticket.status === 'ROUTED' ? 'Ready to start' : 'Work in progress'}</strong>
                  <p>{ticket.status === 'ROUTED'
                    ? 'Start working on this routed Ticket.'
                    : 'Mark this Ticket completed when the work is finished.'}</p>
                </div>
                <label className="review-field lifecycle-note-field">
                  <span>Processing note</span>
                  <textarea
                    rows={2}
                    value={statusNote || (ticket.status === 'ROUTED'
                      ? 'Bắt đầu xử lý Ticket.'
                      : 'Hoàn thành Ticket.')}
                    onChange={(event) => setStatusNote(event.target.value)}
                    disabled={Boolean(busyAction)}
                  />
                </label>
                <div className="lifecycle-status-footer">
                  <span>Changed by: {lifecycleChangedBy}</span>
                  <button
                    className="submit-button lifecycle-submit"
                    type="button"
                    onClick={handleStatusUpdate}
                    disabled={Boolean(busyAction) || ticketLoading}
                  >
                    {busyAction === 'status'
                      ? ticket.status === 'ROUTED' ? 'Đang bắt đầu xử lý…' : 'Đang hoàn thành…'
                      : ticket.status === 'ROUTED' ? 'Bắt đầu xử lý' : 'Hoàn thành Ticket'}
                  </button>
                </div>
              </div>
            )}

            {ticket.status === 'COMPLETED' && (
              <div className="lifecycle-completed" role="status">
                <span className="completed-check" aria-hidden="true">✓</span>
                <div><strong>Ticket đã hoàn thành</strong><p>Trạng thái vòng đời đã được Backend xác nhận.</p></div>
              </div>
            )}

            {ticket.status === 'PENDING_REVIEW' && (
              <form className="review-form" onSubmit={handleReviewSubmit}>
                <div className="review-form-heading"><strong>Manual Review</strong><span>Required while status is PENDING_REVIEW</span></div>
                <div className="review-form-grid">
                  <label className="review-field">
                    <span>Category <b>*</b></span>
                    <select required value={reviewForm.category} onChange={(event) => setReviewForm((current) => ({ ...current, category: event.target.value }))} disabled={Boolean(busyAction)}>
                      <option value="" disabled>Select category</option>
                      {categories.map((category) => <option value={category} key={category}>{category}</option>)}
                    </select>
                  </label>
                  <label className="review-field">
                    <span>Reviewer Name <b>*</b></span>
                    <input required value={reviewForm.reviewerName} onChange={(event) => setReviewForm((current) => ({ ...current, reviewerName: event.target.value }))} disabled={Boolean(busyAction)} />
                  </label>
                  <label className="review-field review-note-field">
                    <span>Review Note <b>*</b></span>
                    <textarea required rows={3} value={reviewForm.note} onChange={(event) => setReviewForm((current) => ({ ...current, note: event.target.value }))} disabled={Boolean(busyAction)} />
                  </label>
                </div>
                <button className="submit-button review-submit" type="submit" disabled={Boolean(busyAction) || !reviewForm.category || !reviewForm.reviewerName.trim() || !reviewForm.note.trim()}>
                  {busyAction === 'review' ? 'Submitting review…' : 'Submit Review'}
                </button>
              </form>
            )}
          </section>

          <section className="surface history-card" aria-labelledby="history-title" aria-busy={historyLoading}>
            <div className="workflow-heading"><div><p className="eyebrow">Audit trail</p><h2 id="history-title">Audit History</h2></div><button className="history-refresh" type="button" onClick={() => loadHistory()} disabled={historyLoading}>{historyLoading ? 'Loading…' : 'Refresh history'}</button></div>
            {historyError && <div className="management-error history-error" role="alert">{historyError}</div>}
            {historyLoading && !history && <div className="history-state" role="status"><span className="dashboard-spinner" aria-hidden="true" />Loading history…</div>}
            {!historyLoading && history?.length === 0 && <div className="history-state history-empty">No audit history has been recorded for this Ticket.</div>}
            {history?.length > 0 && (
              <div className="history-list">
                {history.map((entry, index) => (
                  <article className="history-entry" key={entry.id ?? `${entry.changedAt}-${index}`}>
                    <div className="history-marker" aria-hidden="true" />
                    <div className="history-entry-main">
                      {entry.changeType === 'STATUS' && (
                        <div className="history-change"><span>{entry.oldStatus || '—'}</span><span className="history-arrow" aria-hidden="true">→</span><strong>{entry.newStatus || '—'}</strong></div>
                      )}
                      {entry.changeType !== 'STATUS' && (
                        <div className="history-change"><span>{entry.oldCategory || '—'}</span><span className="history-arrow" aria-hidden="true">→</span><strong>{entry.newCategory || '—'}</strong></div>
                      )}
                      <div className="history-meta"><span>{entry.changedBy || '—'}</span><time>{formatDateTime(entry.changedAt)}</time></div>
                      {entry.note && <p className="history-note">{entry.note}</p>}
                    </div>
                  </article>
                ))}
              </div>
            )}
          </section>
        </div>
      ) : null}
    </>
  )
}
