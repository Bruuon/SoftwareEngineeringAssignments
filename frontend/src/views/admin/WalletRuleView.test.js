import { mount, flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import WalletRuleView from './WalletRuleView.vue'
import * as api from '../../api/wallet'

vi.mock('../../api/wallet', () => ({
  getRules: vi.fn(), listWallets: vi.fn(), saveRule: vi.fn(), changeRuleStatus: vi.fn(),
  adjustLimit: vi.fn(), accrueInterest: vi.fn(),
}))

beforeEach(() => {
  vi.clearAllMocks()
  api.getRules.mockResolvedValue([{ id: 1, kind: 'RECHARGE_REWARD', thresholdAmount: 100, rewardAmount: 5, enabled: true }])
  api.listWallets.mockResolvedValue({ records: [{ id: 9, ownerType: 'CUSTOMER', ownerId: 7, usedOverdraft: 18 }], total: 1 })
})

it.each([
  ['RECHARGE_REWARD', 'rewardAmount', '6'],
  ['WITHDRAW_FEE', 'feeRate', '0.08'],
  ['OVERDRAFT_POLICY', 'dailyRate', '0.0003'],
])('保存 %s 的参数', async (kind, field, value) => {
  const view = mount(WalletRuleView)
  await flushPromises()
  await view.get('select[name="kind"]').setValue(kind)
  await view.get('input[name="' + field + '"]').setValue(value)
  await view.get('form[data-form="rule"]').trigger('submit')
  await flushPromises()
  expect(api.saveRule).toHaveBeenCalledWith(null, expect.objectContaining({ kind, [field]: Number(value) }))
})

it('可编辑、停用规则、查看欠款及触发计息', async () => {
  const view = mount(WalletRuleView)
  await flushPromises()
  expect(view.text()).toContain('18.00')
  await view.get('[data-action="edit-rule"]').trigger('click')
  await view.get('input[name="rewardAmount"]').setValue('8')
  await view.get('form[data-form="rule"]').trigger('submit')
  expect(api.saveRule).toHaveBeenCalledWith(1, expect.objectContaining({ rewardAmount: 8 }))
  await flushPromises()
  await view.get('[data-action="toggle-rule"]').trigger('click')
  expect(api.changeRuleStatus).toHaveBeenCalledWith(1, false)
  await flushPromises()
  await view.get('[data-action="accrue"]').trigger('click')
  expect(api.accrueInterest).toHaveBeenCalledOnce()
})
