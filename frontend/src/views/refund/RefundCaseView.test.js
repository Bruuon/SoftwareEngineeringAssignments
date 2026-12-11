import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { getOrderDetail } from '../../api/order'
import {
  appealRefund, applyForRefund, getCustomerRefund, getMerchantRefund, getPlatformRefund,
  reviewMerchantRefund, reviewPlatformRefund,
} from '../../api/refund'
import RefundCaseView from './RefundCaseView.vue'

vi.mock('element-plus', () => ({ ElMessageBox: { confirm: vi.fn() } }))
vi.mock('../../api/order', () => ({ getOrderDetail: vi.fn() }))
vi.mock('../../api/refund', () => ({
  appealRefund: vi.fn(),
  applyForRefund: vi.fn(),
  getCustomerRefund: vi.fn(),
  getMerchantRefund: vi.fn(),
  getPlatformRefund: vi.fn(),
  reviewMerchantRefund: vi.fn(),
  reviewPlatformRefund: vi.fn(),
  withdrawRefund: vi.fn(),
}))

const order = {
  id: 27,
  orderNo: 'ORD27',
  orderStatus: 3,
  status: 3,
  paymentMethod: 2,
  amount: 26,
  payableAmount: 26,
  shopName: '北门厨房',
  canApplyRefund: true,
}

const items = [{ id: 2, itemName: '香菇鸡肉饭', quantity: 1, amount: 26 }]
const received = '2026-12-11T13:00:00'

function refundCase(refundStatus, extra = {}) {
  return {
    order: { ...order, refundStatus },
    appliedAt: '2026-12-11T12:00:00',
    merchantDueAt: '2026-12-11T14:00:00',
    category: 'NOT_RECEIVED',
    customerReason: '订单显示已送出，尚未收到餐品。',
    items,
    ...extra,
  }
}

async function openPage(audience, path, fallback) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: fallback, component: { template: '<div />' } },
      { path, component: RefundCaseView, props: { audience } },
    ],
  })
  await router.push(path.replace(':id', '27'))
  const view = mount({ template: '<router-view />' }, { global: { plugins: [router] } })
  await flushPromises()
  return view
}

const activeStep = (view) => view.get('[aria-current="step"] .step-label').text()

describe('standalone refund page', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    ElMessageBox.confirm.mockResolvedValue('confirm')
  })

  it('takes a customer from the application form to the receipt and progress on the same page', async () => {
    getOrderDetail.mockResolvedValueOnce({ ...order, details: items })
    getOrderDetail.mockResolvedValue({ ...order, canApplyRefund: false, refundStatus: 'MERCHANT_PENDING' })
    getCustomerRefund.mockResolvedValue(refundCase('MERCHANT_PENDING'))
    const view = await openPage('customer', '/customer/orders/:id/refund', '/customer/orders/:id')

    expect(view.get('h1').text()).toBe('申请退款')
    expect(activeStep(view)).toBe('提交申请')
    expect(view.get('.case-amount').text()).toContain('¥26.00')
    expect(view.get('.case-back').attributes('href')).toBe('/customer/orders/27')
    await view.get('[value="NOT_RECEIVED"]').setValue(true)
    await view.get('textarea').setValue(' 没有收到餐品 ')
    await view.get('form').trigger('submit')
    await flushPromises()

    expect(applyForRefund).toHaveBeenCalledWith('27', { category: 'NOT_RECEIVED', reason: '没有收到餐品' })
    expect(view.get('h1').text()).toBe('退款进度')
    expect(activeStep(view)).toBe('商家处理')
    expect(view.text()).toContain('申请已提交')
    expect(view.find('form').exists()).toBe(false)
  })

  it('shows the platform step after a customer appeals on the progress page', async () => {
    getOrderDetail.mockResolvedValue({ ...order, canApplyRefund: false, refundStatus: 'MERCHANT_REJECTED' })
    getCustomerRefund.mockResolvedValueOnce(refundCase('MERCHANT_REJECTED', {
      merchantReviewedAt: received,
      merchantReason: '配送已交接。',
    }))
    getCustomerRefund.mockResolvedValue(refundCase('PLATFORM_PENDING', { platformReceivedAt: received }))
    const view = await openPage('customer', '/customer/orders/:id/refund', '/customer/orders/:id')

    expect(activeStep(view)).toBe('处理结果')
    expect(view.text()).toContain('配送已交接。')
    await view.findAll('button').find((button) => button.text() === '申请平台介入').trigger('click')
    await view.get('textarea').setValue('收货地址未见餐品')
    await view.get('form').trigger('submit')
    await flushPromises()

    expect(appealRefund).toHaveBeenCalledWith('27', { reason: '收货地址未见餐品' })
    expect(activeStep(view)).toBe('平台处理')
    expect(view.findAll('.step-label')).toHaveLength(4)
    expect(view.text()).toContain('等待平台处理')
  })

  it.each([
    ['merchant', '/merchant/orders/:id/refund', '/merchant/orders', getMerchantRefund, reviewMerchantRefund, 'MERCHANT_PENDING'],
    ['platform', '/admin/refunds/:id', '/admin/refunds', getPlatformRefund, reviewPlatformRefund, 'PLATFORM_PENDING'],
  ])('lets %s review the case from the standalone page', async (audience, path, fallback, read, review, pending) => {
    const platformReceivedAt = audience === 'platform' ? received : undefined
    read.mockResolvedValueOnce(refundCase(pending, { canReview: true, platformReceivedAt }))
    read.mockResolvedValue(refundCase('REFUNDED', { refundedAt: received, platformReceivedAt }))
    const view = await openPage(audience, path, fallback)

    expect(view.get('.case-back').attributes('href')).toBe(fallback)
    await view.get('input[value="true"]').setValue(true)
    await view.get('textarea').setValue('经核对，支持退回实付款项')
    await view.get('form').trigger('submit')
    await flushPromises()

    expect(review).toHaveBeenCalledWith('27', { approved: true, reason: '经核对，支持退回实付款项' })
    expect(activeStep(view)).toBe('处理结果')
    expect(view.text()).toContain('已退金额')
    expect(view.find('form').exists()).toBe(false)
  })

  it('keeps the reason after a failed refund review', async () => {
    getMerchantRefund.mockResolvedValue(refundCase('MERCHANT_PENDING', { canReview: true }))
    reviewMerchantRefund.mockRejectedValue(new Error('钱包服务暂不可用'))
    const view = await openPage('merchant', '/merchant/orders/:id/refund', '/merchant/orders')

    await view.get('input[value="true"]').setValue(true)
    await view.get('textarea').setValue('同意退回款项')
    await view.get('form').trigger('submit')
    await flushPromises()

    expect(view.get('[role="alert"]').text()).toContain('钱包服务暂不可用')
    expect(view.get('textarea').element.value).toBe('同意退回款项')
    expect(activeStep(view)).toBe('商家处理')
  })
})
