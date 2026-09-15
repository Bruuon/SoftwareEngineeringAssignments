import { beforeEach, describe, expect, it, vi } from 'vitest'

import request from '../utils/request'
import {
  changeTemplateStatus,
  claimCoupon,
  createCouponTemplate,
  getClaimableTemplates,
  getCouponOptions,
  getCouponTemplates,
  getMyCoupons,
  inflateCoupon,
  triggerCouponRecall,
} from './coupon'

vi.mock('../utils/request', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
    put: vi.fn(),
  },
}))

describe('coupon api contracts', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('lists my coupons by tab', () => {
    getMyCoupons('used')

    expect(request.get).toHaveBeenCalledWith('/coupons', { params: { tab: 'used' } })
  })

  it('claims a template with requestId', () => {
    claimCoupon(5, 'req-1')

    expect(request.post).toHaveBeenCalledWith('/coupons/claims', { templateId: 5, requestId: 'req-1' })
  })

  it('inflates a coupon by code', () => {
    inflateCoupon('CPN1', 'req-2')

    expect(request.post).toHaveBeenCalledWith('/coupons/CPN1/inflations', { requestId: 'req-2', taskType: undefined })
  })

  it('inflates a coupon with task type', () => {
    inflateCoupon('CPN1', 'req-3', 'SHARE')

    expect(request.post).toHaveBeenCalledWith('/coupons/CPN1/inflations', { requestId: 'req-3', taskType: 'SHARE' })
  })

  it('loads coupon options for a shop order', () => {
    getCouponOptions(900001)

    expect(request.get).toHaveBeenCalledWith('/orders/coupon-options', { params: { shopId: 900001 } })
  })

  it('lists claimable templates', () => {
    getClaimableTemplates()

    expect(request.get).toHaveBeenCalledWith('/coupon-templates/claimable', { params: { shopId: undefined } })
  })

  it('lists claimable templates for a shop', () => {
    getClaimableTemplates(900004)

    expect(request.get).toHaveBeenCalledWith('/coupon-templates/claimable', { params: { shopId: 900004 } })
  })

  it('lists templates for admin with optional status', () => {
    getCouponTemplates(1)

    expect(request.get).toHaveBeenCalledWith('/coupon-templates', { params: { status: 1 } })
  })

  it('lists templates of a merchant shop', () => {
    getCouponTemplates(null, 900004)

    expect(request.get).toHaveBeenCalledWith('/coupon-templates', { params: { status: null, shopId: 900004 } })
  })

  it('creates a template', () => {
    const data = { name: '满30减12', type: 2, faceValue: 12, threshold: 30 }

    createCouponTemplate(data)

    expect(request.post).toHaveBeenCalledWith('/coupon-templates', data)
  })

  it('changes template status', () => {
    changeTemplateStatus(11, 2)

    expect(request.put).toHaveBeenCalledWith('/coupon-templates/11/status', { status: 2 })
  })

  it('triggers newcomer recall', () => {
    triggerCouponRecall()

    expect(request.post).toHaveBeenCalledWith('/coupon-recalls')
  })
})
