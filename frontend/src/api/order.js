import request from '../utils/request'

export const createOrder = (data) => request.post('/orders', data)

export const getOrders = (params) => request.get('/orders', { params })

export const getOrderDetail = (id) => request.get(`/orders/${id}`)

export const cancelOrder = (id, reason) => request.post(`/orders/${id}/cancel`, { reason })

export const confirmOrder = (id) => request.post(`/orders/${id}/confirm`)
