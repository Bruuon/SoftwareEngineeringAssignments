import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ElementPlus from 'element-plus'

import AnalyticsView from './AnalyticsView.vue'
import { getMerchantShopList } from '../../api/shop'
import { getMerchantShopAnalytics } from '../../api/order'

vi.mock('../../api/shop', () => ({
  getMerchantShopList: vi.fn(),
}))

vi.mock('../../api/order', () => ({
  getMerchantShopAnalytics: vi.fn(),
}))

const sampleAnalytics = {
  shopId: 101,
  days: 7,
  totalTurnover: 688.5,
  todayTurnover: 128.0,
  totalOrders: 24,
  validOrders: 20,
  completedOrders: 18,
  cancelledOrders: 4,
  pendingOrders: 2,
  todayOrders: 4,
  avgOrderAmount: 34.43,
  completionRate: 90.0,
  dailyTrends: [
    { date: '2026-12-18', turnover: 560.5, validOrders: 16, cancelledOrders: 3 },
    { date: '2026-12-19', turnover: 128.0, validOrders: 4, cancelledOrders: 1 },
  ],
  topItems: [
    { itemName: '招牌牛肉饭', itemType: 1, quantity: 14, salesAmount: 252.0 },
    { itemName: '番茄鸡蛋面', itemType: 1, quantity: 8, salesAmount: 128.0 },
  ],
}

describe('Merchant AnalyticsView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getMerchantShopList.mockResolvedValue([{ id: 101, shopName: '演示轻食店' }])
    getMerchantShopAnalytics.mockResolvedValue(sampleAnalytics)
  })

  it('loads first shop analytics and renders KPI cards, daily trend, and top items', async () => {
    const wrapper = mount(AnalyticsView, {
      global: { plugins: [ElementPlus] },
    })
    await flushPromises()

    expect(getMerchantShopList).toHaveBeenCalledTimes(1)
    expect(getMerchantShopAnalytics).toHaveBeenCalledWith(101, 7)
    expect(wrapper.text()).toContain('经营数据看板')
    expect(wrapper.text()).toContain('¥128.00')
    expect(wrapper.text()).toContain('¥688.50')
    expect(wrapper.text()).toContain('90.0%')
    expect(wrapper.text()).toContain('招牌牛肉饭')
    expect(wrapper.text()).toContain('14 份')
  })

  it('reloads analytics when switching time period to 14 days', async () => {
    const wrapper = mount(AnalyticsView, {
      global: { plugins: [ElementPlus] },
    })
    await flushPromises()

    const buttons = wrapper.findAll('.range-pill')
    await buttons[1].trigger('click')
    await flushPromises()

    expect(getMerchantShopAnalytics).toHaveBeenLastCalledWith(101, 14)
  })

  it('prefers the first open shop when shop list begins with closed shops and renders retry card on load error', async () => {
    getMerchantShopList.mockResolvedValue([
      { id: 900003, shopName: '演示早餐铺', businessStatus: 2 },
      { id: 900001, shopName: '演示轻食店', businessStatus: 1 },
    ])
    getMerchantShopAnalytics.mockRejectedValueOnce(new Error('网络异常'))

    const wrapper = mount(AnalyticsView, {
      global: { plugins: [ElementPlus] },
    })
    await flushPromises()

    expect(getMerchantShopAnalytics).toHaveBeenCalledWith(900001, 7)
    expect(wrapper.text()).toContain('网络异常')
    expect(wrapper.text()).toContain('重新加载')
  })
})
