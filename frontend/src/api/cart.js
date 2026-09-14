import request from '../utils/request'

export const addCartItem = (data) => request.post('/cart-items', data)

export const getCartItems = () => request.get('/cart-items')

export const updateCartItem = (id, quantity) =>
  request.patch(`/cart-items/${id}`, { quantity })

export const deleteCartItem = (id) => request.delete(`/cart-items/${id}`)

export const clearCart = (shopId) =>
  request.delete('/cart-items', {
    params: { shopId },
  })
