import { beforeEach, describe, expect, it, vi } from 'vitest'

import request from '../utils/request'
import {
  cancelOrder,
  createOrder,
  getMerchantShopAnalytics,
  getOrderDetail,
  getOrders,
} from './order'

vi.mock('../utils/request', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
    put: vi.fn(),
  },
}))

describe('order api contracts', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('creates an order with addressId', () => {
    const data = {
      shopId: 900001,
      addressId: 900001,
      remark: '少放辣',
      couponCode: null,
    }

    createOrder(data)

    expect(request.post).toHaveBeenCalledWith('/orders', data)
    expect(data).not.toHaveProperty('addressBookId')
  })

  it('gets orders with query params', () => {
    const params = { status: 1, shopId: 900001, page: 1, pageSize: 10 }

    getOrders(params)

    expect(request.get).toHaveBeenCalledWith('/orders', { params })
  })

  it('cancels an order with a reason', () => {
    cancelOrder(5, '不想要了')
    expect(request.post).toHaveBeenCalledWith('/orders/5/cancel', { reason: '不想要了' })
  })

  it('gets order detail', () => {
    getOrderDetail(900001)

    expect(request.get).toHaveBeenCalledWith('/orders/900001')
  })

  it('gets merchant shop analytics with period days', () => {
    getMerchantShopAnalytics(101, 14)

    expect(request.get).toHaveBeenCalledWith('/merchant/shops/101/analytics', {
      params: { days: 14 },
    })
  })
})
