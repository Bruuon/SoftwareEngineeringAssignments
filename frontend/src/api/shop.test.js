import { beforeEach, describe, expect, it, vi } from 'vitest'

import request from '../utils/request'
import {
  closeShop,
  createShop,
  getMerchantShopList,
  getShopList,
  openShop,
  updateShop,
} from './shop'

vi.mock('../utils/request', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
  },
}))

describe('shop api contracts', () => {
  beforeEach(() => vi.clearAllMocks())

  it('gets customer shop list', () => {
    const params = { page: 2, pageSize: 5 }
    getShopList(params)
    expect(request.get).toHaveBeenCalledWith('/shops', { params })
  })

  it('gets merchant shop list', () => {
    getMerchantShopList()
    expect(request.get).toHaveBeenCalledWith('/merchant/shops')
  })

  it('creates a shop', () => {
    const data = { shopName: '演示店' }
    createShop(data)
    expect(request.post).toHaveBeenCalledWith('/merchant/shops', data)
  })

  it('updates a shop', () => {
    const data = { phone: '13900000001' }
    updateShop(8, data)
    expect(request.patch).toHaveBeenCalledWith('/merchant/shops/8', data)
  })

  it('closes a shop', () => {
    closeShop(8)
    expect(request.post).toHaveBeenCalledWith('/merchant/shops/8/close')
  })

  it('opens a shop', () => {
    openShop(8)
    expect(request.post).toHaveBeenCalledWith('/merchant/shops/8/open')
  })
})
