import { beforeEach, describe, expect, it, vi } from 'vitest'

import request from '../utils/request'
import {
  createAddress,
  deleteAddress,
  getAddressDetail,
  getAddresses,
  setDefaultAddress,
  updateAddress,
} from './address'

vi.mock('../utils/request', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
    put: vi.fn(),
  },
}))

describe('address api contracts', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('creates an address', () => {
    const data = {
      consignee: '演示顾客',
      phone: '13900000001',
      region: '演示市演示区',
      addressDetail: '幸福路100号',
      label: '公司',
      isDefault: 1,
    }

    createAddress(data)

    expect(request.post).toHaveBeenCalledWith('/addresses', data)
  })

  it('gets address list', () => {
    getAddresses()

    expect(request.get).toHaveBeenCalledWith('/addresses')
  })

  it('gets address detail', () => {
    getAddressDetail(900001)

    expect(request.get).toHaveBeenCalledWith('/addresses/900001')
  })

  it('updates an address', () => {
    const data = { label: '家' }

    updateAddress(900001, data)

    expect(request.patch).toHaveBeenCalledWith('/addresses/900001', data)
  })

  it('deletes an address', () => {
    deleteAddress(900001)

    expect(request.delete).toHaveBeenCalledWith('/addresses/900001')
  })

  it('sets default address', () => {
    setDefaultAddress(900001)

    expect(request.put).toHaveBeenCalledWith('/addresses/900001/default')
  })
})
