import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { getOrderDetail } from '../../api/order'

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

vi.mock('../../api/order', () => ({
  getOrderDetail: vi.fn(),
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
          template: '<button @click="$emit(\'click\')"><slot /></button>',
        },
        ElCard: { template: '<section><slot /></section>' },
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

  it('shows delivery fee and payable amount', async () => {
    getOrderDetail.mockResolvedValue({ ...orderDetail, deliveryFee: 3, discountAmount: 0, payableAmount: 39 })

    const wrapper = await mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('配送费')
    expect(wrapper.text()).toContain('3.00')
    expect(wrapper.text()).toContain('39.00')
  })
})
