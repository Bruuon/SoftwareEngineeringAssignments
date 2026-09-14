import { beforeEach, describe, expect, it, vi } from 'vitest'

import request from '../utils/request'
import {
  getCategories,
  getProductDetail,
  getProducts,
  getShops,
} from './customerShop'

vi.mock('../utils/request', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
    put: vi.fn(),
  },
}))

describe('customer shop api contracts', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('gets shops with query params', () => {
    const params = { status: 1, page: 1, pageSize: 10 }

    getShops(params)

    expect(request.get).toHaveBeenCalledWith('/shops', { params })
  })

  it('gets categories by shop id and type', () => {
    getCategories(900001, 1)

    expect(request.get).toHaveBeenCalledWith('/shops/900001/categories', {
      params: { type: 1 },
    })
  })

  it('gets products by shop id with query params', () => {
    const params = { categoryId: 900001, page: 1, pageSize: 10 }

    getProducts(900001, params)

    expect(request.get).toHaveBeenCalledWith('/shops/900001/products', {
      params,
    })
  })

  it('gets product detail by product id', () => {
    getProductDetail(900001)

    expect(request.get).toHaveBeenCalledWith('/products/900001')
  })
})
