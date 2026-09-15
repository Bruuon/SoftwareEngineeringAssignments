import { beforeEach, describe, expect, it, vi } from 'vitest'

import request from '../utils/request'
import { getCurrentUser, register, updateCurrentUser } from './user'

vi.mock('../utils/request', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
  },
}))

describe('user api contracts', () => {
  beforeEach(() => vi.clearAllMocks())

  it('registers a customer', () => {
    const data = { phone: '13900000001', password: 'secret' }
    register(data)
    expect(request.post).toHaveBeenCalledWith('/users', data)
  })

  it('gets current user', () => {
    getCurrentUser()
    expect(request.get).toHaveBeenCalledWith('/users/me')
  })

  it('updates current user', () => {
    const data = { nickname: '演示顾客' }
    updateCurrentUser(data)
    expect(request.patch).toHaveBeenCalledWith('/users/me', data)
  })
})
