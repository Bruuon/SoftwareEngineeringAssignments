import request from '../utils/request'

export const getShops = (params) => request.get('/shops', { params })

export const getShopMapPoints = () => request.get('/shops/map')

export const getShopDetail = (shopId) => request.get(`/shops/${shopId}`)

export const getCategories = (shopId, type) =>
  request.get(`/shops/${shopId}/categories`, {
    params: { type },
  })

export const getProducts = (shopId, params) => request.get(`/shops/${shopId}/products`, { params })

export const getProductDetail = (productId) => request.get(`/products/${productId}`)
