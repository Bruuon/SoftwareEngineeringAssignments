import { beforeEach, describe, expect, it, vi } from 'vitest'

import request from '../utils/request'
import {
  createSetmeal,
  deleteSetmeal,
  getSetmealDetail,
  getSetmeals,
  updateSetmeal,
} from './setmeal'

vi.mock('../utils/request', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
    put: vi.fn(),
  },
}))

describe('setmeal api contracts', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('lists setmeals of a shop with paging', () => {
    getSetmeals(800001, { page: 1, pageSize: 50 })

    expect(request.get).toHaveBeenCalledWith('/shops/800001/setmeals', { params: { page: 1, pageSize: 50 } })
  })

  it('gets setmeal detail', () => {
    getSetmealDetail(700001)

    expect(request.get).toHaveBeenCalledWith('/setmeals/700001')
  })

  it('creates a setmeal under merchant shop', () => {
    const data = { name: '双人套餐', price: 39.9, categoryId: 12, dishes: [{ dishId: 1, copies: 2 }] }

    createSetmeal(800001, data)

    expect(request.post).toHaveBeenCalledWith('/merchant/shops/800001/setmeals', data)
  })

  it('updates a setmeal with patch', () => {
    updateSetmeal(700001, { status: 0 })

    expect(request.patch).toHaveBeenCalledWith('/merchant/setmeals/700001', { status: 0 })
  })

  it('deletes a setmeal', () => {
    deleteSetmeal(700001)

    expect(request.delete).toHaveBeenCalledWith('/merchant/setmeals/700001')
  })
})
