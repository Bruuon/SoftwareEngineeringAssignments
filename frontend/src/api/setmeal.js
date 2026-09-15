import request from '@/utils/request'

// 顾客/商家共用（商家身份可看到停售的）
export const getSetmeals = (shopId, params) => request.get(`/shops/${shopId}/setmeals`, { params })
export const getSetmealDetail = (id) => request.get(`/setmeals/${id}`)

// 商家侧
export const createSetmeal = (shopId, data) => request.post(`/merchant/shops/${shopId}/setmeals`, data)
export const updateSetmeal = (id, data) => request.patch(`/merchant/setmeals/${id}`, data)
export const deleteSetmeal = (id) => request.delete(`/merchant/setmeals/${id}`)
