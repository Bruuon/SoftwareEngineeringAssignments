import { beforeEach, describe, expect, it, vi } from 'vitest'

import request from '../utils/request'
import { changePassword, login } from './auth'

vi.mock('../utils/request', () => ({
  default: { post: vi.fn(), put: vi.fn() },
}))

describe('auth api contracts', () => {
  beforeEach(() => vi.clearAllMocks())

  it('logs in', () => {
    const data = { phone: '13900000001', password: 'secret' }
    login(data)
    expect(request.post).toHaveBeenCalledWith('/auth/login', data)
  })

  it('changes password', () => {
    const data = { oldPassword: 'old123456', newPassword: 'new654321' }
    changePassword(data)
    expect(request.put).toHaveBeenCalledWith('/auth/password', data)
  })
})
