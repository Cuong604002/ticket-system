import { useState } from 'react'
import { createTicket } from '../../api/ticketApi.js'

const initialValues = { customerName: '', content: '' }

function getErrorMessage(error) {
  if (!error.response) {
    return 'Không thể kết nối tới Backend. Hãy kiểm tra Backend đang chạy tại localhost:8080 rồi thử lại.'
  }

  const { status, data } = error.response
  const serverMessage = data?.detail || data?.message || data?.title

  if (status === 400 || status === 422) {
    return serverMessage || 'Thông tin gửi lên chưa hợp lệ. Vui lòng kiểm tra lại các trường bắt buộc.'
  }
  if (status >= 500) {
    return serverMessage || 'Backend gặp lỗi khi tạo Ticket. Vui lòng thử lại sau.'
  }
  return serverMessage || `Không thể tạo Ticket (HTTP ${status}). Vui lòng kiểm tra yêu cầu và thử lại.`
}

export default function CreateTicketForm() {
  const [values, setValues] = useState(initialValues)
  const [fieldErrors, setFieldErrors] = useState({})
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [notice, setNotice] = useState(null)

  function handleChange(event) {
    const { name, value } = event.target
    setValues((current) => ({ ...current, [name]: value }))
    setFieldErrors((current) => ({ ...current, [name]: '' }))
    setNotice(null)
  }

  async function handleSubmit(event) {
    event.preventDefault()
    if (isSubmitting) return

    const nextErrors = {}
    if (!values.customerName.trim()) nextErrors.customerName = 'Vui lòng nhập tên khách hàng.'
    if (!values.content.trim()) nextErrors.content = 'Vui lòng nhập nội dung yêu cầu.'
    setFieldErrors(nextErrors)
    setNotice(null)
    if (Object.keys(nextErrors).length) return

    setIsSubmitting(true)
    try {
      const ticket = await createTicket({
        customerName: values.customerName.trim(),
        content: values.content.trim(),
      })
      setValues(initialValues)
      setFieldErrors({})
      setNotice({
        type: 'success',
        ticketCode: ticket.ticketCode,
        status: ticket.status,
      })
    } catch (error) {
      setNotice({ type: 'error', message: getErrorMessage(error) })
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <section className="surface create-ticket-card" aria-labelledby="create-ticket-title">
      <div className="form-card-heading">
        <div>
          <p className="eyebrow">New request</p>
          <h2 id="create-ticket-title">Create a Ticket</h2>
          <p className="form-description">Enter the customer details and describe the issue.</p>
        </div>
        <span className="required-note"><span aria-hidden="true">*</span> Required</span>
      </div>

      {notice?.type === 'success' && (
        <div className="form-notice success-notice" role="status" aria-live="polite">
          <span className="notice-icon" aria-hidden="true">✓</span>
          <div><strong>Ticket created successfully</strong><p>Ticket code: <b>{notice.ticketCode || 'Not provided'}</b><span className="notice-separator">·</span>Status: <b>{notice.status || 'Not provided'}</b></p></div>
        </div>
      )}
      {notice?.type === 'error' && <div className="form-notice error-notice" role="alert">{notice.message}</div>}

      <form className="ticket-form" onSubmit={handleSubmit} noValidate>
        <div className="form-field">
          <label htmlFor="customerName">Customer name <span aria-hidden="true">*</span></label>
          <input id="customerName" name="customerName" type="text" autoComplete="name" maxLength={150} value={values.customerName} onChange={handleChange} placeholder="Enter the customer's name" aria-invalid={Boolean(fieldErrors.customerName)} aria-describedby={fieldErrors.customerName ? 'customerName-error' : undefined} disabled={isSubmitting} />
          {fieldErrors.customerName && <p className="field-error" id="customerName-error">{fieldErrors.customerName}</p>}
        </div>

        <div className="form-field">
          <label htmlFor="content">Request details <span aria-hidden="true">*</span></label>
          <textarea id="content" name="content" rows={6} value={values.content} onChange={handleChange} placeholder="Describe the customer's request or issue" aria-invalid={Boolean(fieldErrors.content)} aria-describedby={fieldErrors.content ? 'content-error' : 'content-hint'} disabled={isSubmitting} />
          {fieldErrors.content ? <p className="field-error" id="content-error">{fieldErrors.content}</p> : <p className="field-hint" id="content-hint">Include enough detail to help the service team understand the request.</p>}
        </div>

        <div className="form-footer">
          <p className="privacy-note">Ticket classification and routing are not triggered by this form.</p>
          <button className="submit-button" type="submit" disabled={isSubmitting}>
            {isSubmitting && <span className="button-spinner" aria-hidden="true" />}
            {isSubmitting ? 'Sending request…' : 'Gửi yêu cầu'}
          </button>
        </div>
      </form>
    </section>
  )
}
