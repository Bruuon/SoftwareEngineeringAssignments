import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import {
  getPointBalance,
  getPointGoods,
  getPointRedemptions,
  redeemPointGoods,
} from '../../api/points'
import PointMallView from './PointMallView.vue'

vi.mock('../../api/points', () => ({
  getPointBalance: vi.fn(),
  getPointGoods: vi.fn(),
  getPointRedemptions: vi.fn(),
  redeemPointGoods: vi.fn(),
}))

const voucher = {
  id: 1, name: '甜品兑换券', pointsPrice: 300, stock: 2, pickupLocation: '演示轻食店',
}
const redemption = {
  redemptionNo: 'VOUCHER-1', goodsName: voucher.name, points: 300,
  pickupLocation: voucher.pickupLocation, createdAt: '2026-12-12T18:00:00',
}

function button(wrapper, label) {
  return wrapper.findAll('button').find((item) => item.text() === label)
}

describe('积分商城', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    getPointGoods.mockResolvedValue([voucher])
    getPointBalance.mockResolvedValue({ availablePoints: 500 })
    getPointRedemptions.mockResolvedValue({ records: [], page: 1, total: 0 })
  })

  it('列出到店商品和所需积分，售罄时不能提交兑换', async () => {
    getPointGoods.mockResolvedValue([voucher, { ...voucher, id: 2, name: '已兑完的券', stock: 0 }])
    const view = mount(PointMallView)
    await flushPromises()

    expect(view.text()).toContain('甜品兑换券')
    expect(view.text()).toContain('演示轻食店')
    expect(view.text()).toContain('300 积分')
    expect(button(view, '已售罄').attributes('disabled')).toBeDefined()
    expect(redeemPointGoods).not.toHaveBeenCalled()
  })

  it('兑换成功后显示兑换码并更新可用积分、库存和记录', async () => {
    redeemPointGoods.mockResolvedValue(redemption)
    getPointGoods.mockResolvedValueOnce([voucher]).mockResolvedValueOnce([{ ...voucher, stock: 1 }])
    getPointBalance.mockResolvedValueOnce({ availablePoints: 500 }).mockResolvedValueOnce({ availablePoints: 200 })
    getPointRedemptions.mockResolvedValueOnce({ records: [], page: 1, total: 0 })
      .mockResolvedValueOnce({ records: [redemption], page: 1, total: 1 })
    const view = mount(PointMallView)
    await flushPromises()

    expect(button(view, '兑换')).toBeTruthy()
    await button(view, '兑换').trigger('click')
    await flushPromises()

    expect(redeemPointGoods).toHaveBeenCalledWith({ goodsId: 1, requestId: expect.any(String) })
    expect(view.get('[role="status"]').text()).toContain('VOUCHER-1')
    expect(view.get('[aria-label="我的兑换记录"]').text()).toContain('VOUCHER-1')
    expect(view.text()).toContain('可用积分 200')
    expect(view.text()).toContain('库存 1')
  })

  it('兑换请求失败可重试，并复用首次的请求编号', async () => {
    redeemPointGoods.mockRejectedValueOnce(new Error('请求失败，请重试')).mockResolvedValueOnce(redemption)
    const view = mount(PointMallView)
    await flushPromises()

    expect(button(view, '兑换')).toBeTruthy()
    await button(view, '兑换').trigger('click')
    await flushPromises()
    expect(view.get('[role="alert"]').text()).toContain('请求失败，请重试')

    expect(button(view, '兑换')).toBeTruthy()
    await button(view, '兑换').trigger('click')
    await flushPromises()

    expect(redeemPointGoods).toHaveBeenCalledTimes(2)
    expect(redeemPointGoods.mock.calls[0][0]).toEqual(redeemPointGoods.mock.calls[1][0])
  })
})
