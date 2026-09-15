import { beforeEach, describe, expect, it, vi } from 'vitest'

import request from '../utils/request'
import { registerMerchant } from './merchant'

vi.mock('../utils/request', () => ({
  default: { post: vi.fn() },
}))

describe('merchant api contracts', () => {
  beforeEach(() => vi.clearAllMocks())

  it('registers a merchant', () => {
    const data = { username: 'merchant', password: 'secret' }
    registerMerchant(data)
    expect(request.post).toHaveBeenCalledWith('/merchants', data)
  })
})
