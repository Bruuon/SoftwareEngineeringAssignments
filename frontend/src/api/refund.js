import request from '../utils/request'

const customer = (id) => `/orders/${id}/refund`
const merchant = (id) => `/merchant/orders/${id}/refund`
const platform = (id) => `/admin/refunds/${id}`

export const applyForRefund = (id, data) => request.post(customer(id), data)
export const getCustomerRefund = (id) => request.get(customer(id))
export const withdrawRefund = (id) => request.post(`${customer(id)}/withdraw`)
export const appealRefund = (id, data) => request.post(`${customer(id)}/appeal`, data)
export const getMerchantRefund = (id) => request.get(merchant(id))
export const reviewMerchantRefund = (id, data) => request.post(`${merchant(id)}/review`, data)
export const getPlatformRefunds = (params) => request.get('/admin/refunds', { params })
export const getPlatformRefund = (id) => request.get(platform(id))
export const reviewPlatformRefund = (id, data) => request.post(`${platform(id)}/review`, data)
