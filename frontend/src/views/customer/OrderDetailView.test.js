import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ElMessageBox } from 'element-plus'
import { confirmOrder, cancelOrder, getOrderDetail } from '../../api/order'
import { applyForRefund, getCustomerRefund } from '../../api/refund'

const routerMocks = vi.hoisted(() => ({
  push: vi.fn(),
  route: {
    params: {
      id: '990001',
    },
  },
}))

vi.mock('vue-router', () => ({
  useRoute: () => routerMocks.route,
  useRouter: () => ({
    push: routerMocks.push,
  }),
}))

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn() },
  ElMessageBox: { confirm: vi.fn() },
}))

vi.mock('../../api/order', () => ({
  confirmOrder: vi.fn(),
  cancelOrder: vi.fn(),
  getOrderDetail: vi.fn(),
}))

vi.mock('../../api/refund', () => ({
  applyForRefund: vi.fn(), getCustomerRefund: vi.fn(), appealRefund: vi.fn(), withdrawRefund: vi.fn(),
}))

const orderDetail = {
  id: 990001,
  orderNo: 'ORD202609140001',
  shopName: '演示轻食店',
  status: 3,
  amount: 36,
  consignee: '张三',
  phone: '13900000001',
  region: '上海市浦东新区',
  addressDetail: '世纪大道100号',
  createdAt: '2026-09-14 18:30:00',
  details: [
    {
      id: 1,
      itemName: '招牌牛肉饭',
      unitPrice: 18,
      quantity: 2,
      amount: 36,
    },
  ],
}

let orderDetailView
let orderDetailViewLoadFailed = false

async function resolveOrderDetailView() {
  if (!orderDetailView && !orderDetailViewLoadFailed) {
    try {
      orderDetailView = (await import('./OrderDetailView.vue')).default
    } catch {
      orderDetailViewLoadFailed = true
    }
  }

  return orderDetailView || { template: '<div></div>' }
}

async function mountView() {
  return mount(await resolveOrderDetailView(), {
    global: {
      stubs: {
        ElButton: {
          // 不声明 emits 时原生 click 与 $emit 会各触发一次，处理函数被调两遍
          emits: ['click'],
          template: '<button @click="$emit(\'click\')"><slot /></button>',
        },
        ElCard: { template: '<section><slot /></section>' },
        ElDrawer: { template: '<section><slot /></section>' },
      },
    },
  })
}

function listButton(wrapper) {
  const button = wrapper.findAll('button').find((item) => item.text().includes('返回订单列表'))
  expect(button).toBeTruthy()
  return button
}

describe('OrderDetailView', () => {
  it('已派送的钱包订单可确认收货', async () => {
    getOrderDetail.mockResolvedValue({ ...orderDetail, status: 3, paymentMethod: 2 })
    const view = await mountView()
    await flushPromises()
    expect(view.text()).toContain('钱包支付')
    const button = view.findAll('button').find(item => item.text().includes('确认收货'))
    expect(button).toBeTruthy()
    await button.trigger('click')
    await flushPromises()
    expect(confirmOrder).toHaveBeenCalledWith(990001)
  })

  beforeEach(() => {
    vi.clearAllMocks()
    routerMocks.route.params.id = '990001'
  })

  it('loads order detail by route id on mount', async () => {
    getOrderDetail.mockResolvedValue(orderDetail)

    await mountView()
    await flushPromises()

    expect(getOrderDetail).toHaveBeenCalledWith(990001)
  })

  it('shows order, address, amount and detail items', async () => {
    getOrderDetail.mockResolvedValue(orderDetail)

    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('ORD202609140001')
    expect(wrapper.text()).toContain('演示轻食店')
    expect(wrapper.text()).toContain('已派送')
    expect(wrapper.text()).not.toContain('状态：3')
    expect(wrapper.text()).toContain('36')
    expect(wrapper.text()).toContain('张三')
    expect(wrapper.text()).toContain('13900000001')
    expect(wrapper.text()).toContain('上海市浦东新区')
    expect(wrapper.text()).toContain('世纪大道100号')
    expect(wrapper.text()).toContain('招牌牛肉饭')
    expect(wrapper.text()).toContain('2')
  })

  it('safely shows unknown status values', async () => {
    getOrderDetail.mockResolvedValue({ ...orderDetail, status: null })

    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('状态未知')
  })

  it('shows failure message when order detail cannot load', async () => {
    getOrderDetail.mockRejectedValue(new Error('订单详情加载失败'))

    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('订单详情加载失败')
  })

  it('returns to order list', async () => {
    getOrderDetail.mockResolvedValue(orderDetail)

    const wrapper = await mountView()
    await flushPromises()
    await listButton(wrapper).trigger('click')

    expect(routerMocks.push).toHaveBeenCalledWith('/customer/orders')
  })

  it('cancels a pending-dispatch order after confirmation and reloads', async () => {
    getOrderDetail.mockResolvedValue({
      ...orderDetail, status: 2, paymentMethod: 2, payableAmount: 36, couponCode: 'ORDER-COUPON',
    })
    cancelOrder.mockResolvedValue(null)
    ElMessageBox.confirm.mockResolvedValue('confirm')

    const wrapper = await mountView()
    await flushPromises()
    const cancelButton = wrapper.findAll('button').find((b) => b.text().includes('取消订单'))
    expect(cancelButton).toBeTruthy()
    const loadsBeforeCancel = getOrderDetail.mock.calls.length
    await cancelButton.trigger('click')
    await flushPromises()

    expect(cancelOrder).toHaveBeenCalledWith(990001, null)
    expect(ElMessageBox.confirm.mock.lastCall[0]).toContain('实付 ¥36.00 将退回原付款钱包')
    expect(ElMessageBox.confirm.mock.lastCall[0]).toContain('红包按原有效期退回')
    expect(getOrderDetail.mock.calls.length).toBe(loadsBeforeCancel + 1)
  })

  it('does not cancel when the confirmation is dismissed', async () => {
    getOrderDetail.mockResolvedValue({ ...orderDetail, status: 2 })
    ElMessageBox.confirm.mockRejectedValue('cancel')

    const wrapper = await mountView()
    await flushPromises()
    await wrapper.findAll('button').find((b) => b.text().includes('取消订单')).trigger('click')
    await flushPromises()

    expect(cancelOrder).not.toHaveBeenCalled()
  })

  it('hides the cancel button once the order is dispatched', async () => {
    getOrderDetail.mockResolvedValue({ ...orderDetail, status: 3 })

    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.findAll('button').find((b) => b.text().includes('取消订单'))).toBeUndefined()
  })

  it('shows the backend message when cancellation is rejected', async () => {
    getOrderDetail.mockResolvedValue({ ...orderDetail, status: 2 })
    cancelOrder.mockRejectedValue(new Error('只有待派送的订单可以取消'))
    ElMessageBox.confirm.mockResolvedValue('confirm')

    const wrapper = await mountView()
    await flushPromises()
    await wrapper.findAll('button').find((b) => b.text().includes('取消订单')).trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('只有待派送的订单可以取消')
  })

  it('shows delivery fee and payable amount', async () => {
    getOrderDetail.mockResolvedValue({ ...orderDetail, deliveryFee: 3, discountAmount: 0, payableAmount: 39 })

    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('配送费')
    expect(wrapper.text()).toContain('3.00')
    expect(wrapper.text()).toContain('39.00')
  })

  it('changes the existing refund entry to progress after submitting the application', async () => {
    getOrderDetail.mockResolvedValue({ ...orderDetail, canApplyRefund: true, payableAmount: 36, paymentMethod: 2 })
    applyForRefund.mockResolvedValue(null)
    getCustomerRefund.mockResolvedValue({
      order: { orderStatus: 3, refundStatus: 'MERCHANT_PENDING', amount: 36, paymentMethod: 2 },
      appliedAt: '2026-12-11T12:00:00', merchantDueAt: '2026-12-11T14:00:00', category: 'NOT_RECEIVED',
    })
    const wrapper = await mountView()
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '申请退款').trigger('click')
    await wrapper.get('select').setValue('NOT_RECEIVED')
    await wrapper.get('textarea').setValue('尚未收到餐品')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(applyForRefund).toHaveBeenCalledWith(990001, { category: 'NOT_RECEIVED', reason: '尚未收到餐品' })
    const buttons = wrapper.findAll('button').map((button) => button.text())
    expect(buttons.filter((label) => label === '查看退款进度')).toHaveLength(1)
    expect(buttons).not.toContain('申请退款')
  })
})
