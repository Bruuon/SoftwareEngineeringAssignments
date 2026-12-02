import { flushPromises, mount } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import MerchantWalletView from './MerchantWalletView.vue'
import * as api from '../../api/wallet'

vi.mock('../../api/wallet', () => ({
  getWallet: vi.fn(), transactions: vi.fn(), withdraw: vi.fn(),
}))

it('展示冻结货款和可提现本金，按类型查流水并申请提现', async () => {
  api.getWallet.mockResolvedValue({ balance: { frozenBalance: 25, principalBalance: 80 }, rules: [] })
  api.transactions.mockResolvedValue({ records: [], total: 0 })
  const page = mount(MerchantWalletView)
  await flushPromises()
  expect(page.text()).toContain('25.00')
  expect(page.text()).toContain('80.00')
  await page.get('select[name="txType"]').setValue('ORDER_SETTLE_UNFREEZE')
  await flushPromises()
  expect(api.transactions).toHaveBeenLastCalledWith(expect.objectContaining({ txType: 'ORDER_SETTLE_UNFREEZE' }))
  await page.get('button[data-action="withdraw"]').trigger('click')
  await page.get('input[name="amount"]').setValue('20')
  await page.get('input[name="bankCardNo"]').setValue('demo-card')
  await page.get('form').trigger('submit')
  await flushPromises()
  expect(api.withdraw).toHaveBeenCalledWith(expect.objectContaining({ amount: '20', bankCardNo: 'demo-card' }))
})
