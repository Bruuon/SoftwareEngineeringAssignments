import { beforeEach, describe, expect, it, vi } from 'vitest'

import request from '../utils/request'
import {
  addCartItem,
  clearCart,
  deleteCartItem,
  getCartItems,
  updateCartItem,
} from './cart'

vi.mock('../utils/request', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
    put: vi.fn(),
  },
}))

describe('cart api contracts', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('adds a cart item to /cart-items', () => {
    const data = {
      itemType: 1,
      productId: 900001,
      setmealId: null,
      quantity: 2,
      dishFlavor: '微辣',
    }

    addCartItem(data)

    expect(request.post).toHaveBeenCalledWith('/cart-items', data)
  })

  it('gets cart items from /cart-items', () => {
    getCartItems()

    expect(request.get).toHaveBeenCalledWith('/cart-items')
  })

  it('updates cart item quantity', () => {
    updateCartItem(12, 3)

    expect(request.patch).toHaveBeenCalledWith('/cart-items/12', {
      quantity: 3,
    })
  })

  it('deletes one cart item', () => {
    deleteCartItem(12)

    expect(request.delete).toHaveBeenCalledWith('/cart-items/12')
  })

  it('clears cart items by shop id', () => {
    clearCart(900001)

    expect(request.delete).toHaveBeenCalledWith('/cart-items', {
      params: { shopId: 900001 },
    })
  })
})
