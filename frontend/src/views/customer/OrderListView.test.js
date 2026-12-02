import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import OrderListView from './OrderListView.vue'
import { confirmOrder, getOrders } from '../../api/order'

const routerMocks = vi.hoisted(() => ({
  push: vi.fn(),
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({
    push: routerMocks.push,
  }),
}))

vi.mock('../../api/order', () => ({
  confirmOrder: vi.fn(),
  getOrders: vi.fn(),
}))

const orderPage = {
  records: [
    {
      id: 990001,
      orderNo: 'ORD202609140001',
      shopName: '演示轻食店',
      status: 2,
      amount: 36,
      consignee: '张三',
      createdAt: '2026-09-14 18:30:00',
    },
  ],
  total: 1,
  page: 1,
  pageSize: 10,
}

function mountView() {
  return mount(OrderListView, {
    global: {
      stubs: {
        ElButton: {
          template: '<button @click="$emit(\'click\')"><slot /></button>',
        },
        ElCard: { template: '<section><slot /></section>' },
        ElEmpty: { template: '<div>暂无订单</div>' },
      },
      mocks: {
        $router: {
          back: vi.fn(),
        },
      },
    },
  })
}

function detailButton(wrapper) {
  const button = wrapper.findAll('button').find((item) => item.text().includes('详情'))
  expect(button).toBeTruthy()
  return button
}

describe('OrderListView', () => {
  it('已派送的钱包订单可确认收货', async () => {
    getOrders.mockResolvedValue({ ...orderPage, records: [{ ...orderPage.records[0], status: 3, paymentMethod: 2 }] })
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
  })

  it('loads orders with the first page params on mount', async () => {
    getOrders.mockResolvedValue(orderPage)

    mountView()
    await flushPromises()

    expect(getOrders).toHaveBeenCalledWith({ page: 1, pageSize: 10 })
  })

  it('shows order number, shop, status, amount, consignee and created time', async () => {
    getOrders.mockResolvedValue(orderPage)

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('ORD202609140001')
    expect(wrapper.text()).toContain('演示轻食店')
    expect(wrapper.text()).toContain('待派送')
    expect(wrapper.text()).not.toContain('状态：2')
    expect(wrapper.text()).toContain('36')
    expect(wrapper.text()).toContain('张三')
    expect(wrapper.text()).toContain('2026-09-14 18:30:00')
  })

  it('safely shows unknown status values', async () => {
    getOrders.mockResolvedValue({
      ...orderPage,
      records: [{ ...orderPage.records[0], status: 6 }],
    })

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('未知状态（6）')
  })

  it('navigates to order detail when an order is clicked', async () => {
    getOrders.mockResolvedValue(orderPage)

    const wrapper = mountView()
    await flushPromises()
    await detailButton(wrapper).trigger('click')

    expect(routerMocks.push).toHaveBeenCalledWith('/customer/orders/990001')
  })

  it('shows empty order state', async () => {
    getOrders.mockResolvedValue({ ...orderPage, records: [], total: 0 })

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('暂无订单')
  })

  it('shows failure message when orders cannot load', async () => {
    getOrders.mockRejectedValue(new Error('订单加载失败'))

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('订单加载失败')
  })
})
