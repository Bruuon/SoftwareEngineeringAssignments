import { beforeEach, describe, expect, it, vi } from 'vitest'

import request from '../utils/request'
import { login } from './auth'

vi.mock('../utils/request', () => ({
  default: { post: vi.fn() },
}))

describe('auth api contracts', () => {
  beforeEach(() => vi.clearAllMocks())

  it('logs in', () => {
    const data = { phone: '13900000001', password: 'secret' }
    login(data)
    expect(request.post).toHaveBeenCalledWith('/auth/login', data)
  })
})
