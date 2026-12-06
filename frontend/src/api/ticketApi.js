import axiosClient from './axiosClient.js'

export async function getAllTickets(config) {
  const response = await axiosClient.get('/tickets', config)
  return response.data
}

export async function getPendingReviewTickets(config) {
  const response = await axiosClient.get('/tickets/pending-review', config)
  return response.data
}

export async function getTicketById(id, config) {
  const response = await axiosClient.get(`/tickets/${id}`, config)
  return response.data
}

export async function classifyTicket(id) {
  const response = await axiosClient.post(`/tickets/${id}/classify`)
  return response.data
}

export async function reviewTicket(id, payload) {
  const response = await axiosClient.post(`/tickets/${id}/review`, payload)
  return response.data
}

export async function getTicketHistory(id, config) {
  const response = await axiosClient.get(`/tickets/${id}/history`, config)
  return response.data
}

export async function routeTicket(id) {
  const response = await axiosClient.post(`/tickets/${id}/route`)
  return response.data
}

export async function updateTicketStatus(id, payload) {
  const response = await axiosClient.patch(`/tickets/${id}/status`, payload)
  return response.data
}

export async function createTicket(payload) {
  const response = await axiosClient.post('/tickets', payload)
  return response.data
}
