import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import WalletView from './WalletView.vue'
import * as api from '../../api/wallet'

vi.mock('../../api/wallet', () => ({
  getWallet: vi.fn(), transactions: vi.fn(), recharge: vi.fn(), withdraw: vi.fn(),
  activateVip: vi.fn(), repay: vi.fn(),
}))

beforeEach(() => {
  vi.clearAllMocks()
  api.getWallet.mockResolvedValue({
    balance: { principalBalance: 81, bonusBalance: 7, overdraftLimit: 500, usedOverdraft: 12, accruedInterest: 0.35 },
    rules: [
      { kind: 'RECHARGE_REWARD', thresholdAmount: 100, rewardAmount: 5, enabled: true },
      { kind: 'WITHDRAW_FEE', feeRate: 0.10, minimumFee: 0.01, enabled: true },
    ],
  })
  api.transactions.mockResolvedValue({ records: [], total: 0 })
})

async function open() {
  const wrapper = mount(WalletView)
  await flushPromises()
  return wrapper
}

it('展示本金、赠金、额度、欠款及利息', async () => {
  const view = await open()
  for (const value of ['81.00', '7.00', '500.00', '12.00', '0.35']) {
    expect(view.text()).toContain(value)
  }
})

it.each([
  ['充值', 'recharge', '100', '5.00'],
  ['提现', 'withdraw', '20', '2.00'],
  ['还款', 'repay', '10', ''],
])('%s 显示预览并提交用户输入', async (label, method, amount, preview) => {
  const view = await open()
  await view.get('button[data-action="' + method + '"]').trigger('click')
  await view.get('input[name="amount"]').setValue(amount)
  if (method === 'withdraw') {
    await view.get('input[name="bankCardNo"]').setValue('demo-card')
  }
  if (preview) expect(view.get('form').text()).toContain(preview)
  await view.get('form').trigger('submit')
  await flushPromises()
  expect(api[method]).toHaveBeenCalledWith(expect.objectContaining({ amount, requestNo: expect.any(String) }))
})

it('激活 VIP 后刷新账户', async () => {
  const view = await open()
  await view.get('button[data-action="vip"]').trigger('click')
  await flushPromises()
  expect(api.activateVip).toHaveBeenCalledOnce()
  expect(api.getWallet).toHaveBeenCalledTimes(2)
})

it('提现预览按分四舍五入，手续费和到账金额合计等于提现额', async () => {
  const view = await open()
  await view.get('button[data-action="withdraw"]').trigger('click')
  await view.get('input[name="amount"]').setValue('0.15')
  expect(view.get('form').text()).toContain('手续费 ￥0.02')
  expect(view.get('form').text()).toContain('预计到账 ￥0.13')
})
