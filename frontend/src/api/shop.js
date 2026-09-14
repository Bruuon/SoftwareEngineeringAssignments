import request from '@/utils/request'

export const getShopList = () => request.get('/merchant/shops')
export const createShop = (data) => request.post('/merchant/shops', data)
export const updateShop = (shopId, data) => request.patch(`/merchant/shops/${shopId}`, data)
export const closeShop = (shopId) => request.post(`/merchant/shops/${shopId}/close`)
export const openShop = (shopId) => request.post(`/merchant/shops/${shopId}/open`)