import request from '../utils/request'

export const createOrder = (data) => request.post('/orders', data)

export const getOrders = (params) => request.get('/orders', { params })

export const getOrderDetail = (id) => request.get(`/orders/${id}`)
