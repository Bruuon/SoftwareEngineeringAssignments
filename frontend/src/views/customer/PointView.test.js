import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { getPointBalance, getPointTransactions, getPointSignIn, signInForPoints } from '../../api/points'
import PointView from './PointView.vue'

vi.mock('../../api/points', () => ({
  getPointBalance: vi.fn(),
  getPointTransactions: vi.fn(),
  getPointSignIn: vi.fn(),
  signInForPoints: vi.fn(),
}))

const earned = {
  txNo: '1',
  txType: 'EARN',
  points: 50,
  balanceAfter: 50,
  createdAt: '2026-12-12T12:00:00',
}
const spent = {
  txNo: '2',
  txType: 'SPEND',
  points: 15,
  balanceAfter: 35,
  createdAt: '2026-12-12T13:30:00',
}

function button(wrapper, text) {
  return wrapper.findAll('button').find((item) => item.text() === text)
}

describe('我的积分', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    getPointSignIn.mockResolvedValue({ signedIn: false, available: true })
    getPointBalance.mockResolvedValue({ availablePoints: 35 })
  })

  it('shows the available points and pages through signed transactions', async () => {
    getPointTransactions
      .mockResolvedValueOnce({ records: [spent], page: 1, pageSize: 10, total: 11 })
      .mockResolvedValueOnce({ records: [earned], page: 2, pageSize: 10, total: 11 })

    const view = mount(PointView)
    await flushPromises()

    expect(getPointBalance).toHaveBeenCalled()
    expect(getPointTransactions).toHaveBeenNthCalledWith(1, { page: 1, pageSize: 10 })
    expect(view.get('[aria-label="可用积分"]').text()).toContain('35')
    expect(view.get('tbody').text()).toContain('订单抵扣')
    expect(view.get('tbody').text()).toContain('-15')
    expect(button(view, '上一页').attributes('disabled')).toBeDefined()

    await button(view, '下一页').trigger('click')
    await flushPromises()

    expect(getPointTransactions).toHaveBeenNthCalledWith(2, { page: 2, pageSize: 10 })
    expect(view.get('tbody').text()).toContain('获取积分')
    expect(view.get('tbody').text()).toContain('+50')
    expect(button(view, '下一页').attributes('disabled')).toBeDefined()
  })

  it('shows an empty state and zero balance for a new customer', async () => {
    getPointBalance.mockResolvedValue({ availablePoints: 0 })
    getPointTransactions.mockResolvedValue({ records: [], page: 1, pageSize: 10, total: 0 })

    const view = mount(PointView)
    await flushPromises()

    expect(view.get('[aria-label="可用积分"]').text()).toContain('0')
    expect(view.text()).toContain('暂无积分明细')
    expect(button(view, '下一页')).toBeUndefined()
  })

  it('区分商城兑换与订单抵扣流水', async () => {
    getPointTransactions.mockResolvedValue({
      records: [{ ...spent, sourceType: 'MALL' }], page: 1, pageSize: 10, total: 1,
    })
    const view = mount(PointView)
    await flushPromises()

    expect(view.get('tbody').text()).toContain('商城兑换')
    expect(view.get('tbody').text()).toContain('-15')
  })

  it('签到后显示奖励、刷新余额和流水，并禁用当天重复提交', async () => {
    getPointTransactions.mockResolvedValueOnce({ records: [], page: 1, total: 0 })
      .mockResolvedValueOnce({ records: [{ ...earned, sourceType: 'SIGN_IN', points: 12 }], page: 1, total: 1 })
    getPointBalance.mockResolvedValueOnce({ availablePoints: 35 }).mockResolvedValueOnce({ availablePoints: 47 })
    signInForPoints.mockResolvedValue({ signedIn: true, points: 12 })
    const view = mount(PointView)
    await flushPromises()
    const sign = button(view, '每日签到')
    expect(sign).toBeTruthy()
    await sign.trigger('click')
    await flushPromises()
    expect(signInForPoints).toHaveBeenCalledTimes(1)
    expect(button(view, '今日已签到').attributes('disabled')).toBeDefined()
    expect(view.text()).toContain('获得 12 积分')
    expect(view.get('tbody').text()).toContain('签到奖励')
    expect(view.get('[aria-label="可用积分"]').text()).toContain('47')
  })

  it('shows a failed request and retries the same page', async () => {
    getPointTransactions
      .mockRejectedValueOnce(new Error('积分服务暂不可用'))
      .mockResolvedValueOnce({ records: [spent], page: 1, pageSize: 10, total: 1 })

    const view = mount(PointView)
    await flushPromises()

    expect(view.get('[role="alert"]').text()).toContain('积分服务暂不可用')
    await button(view, '重试').trigger('click')
    await flushPromises()

    expect(getPointTransactions).toHaveBeenNthCalledWith(2, { page: 1, pageSize: 10 })
    expect(view.find('[role="alert"]').exists()).toBe(false)
    expect(view.get('tbody').text()).toContain('订单抵扣')
  })
})
