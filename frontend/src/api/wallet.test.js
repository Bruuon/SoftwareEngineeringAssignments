import { describe, expect, it, vi } from 'vitest'
import * as wallet from './wallet'
import request from '../utils/request'

vi.mock('../utils/request', () => ({ default: { get: vi.fn(), post: vi.fn() } }))

describe('钱包请求', () => {
  it('读取自己的账户并分页筛选流水', () => {
    wallet.getWallet()
    expect(request.get).toHaveBeenCalledWith('/wallets/me')
    const filters = { page: 2, txType: 'WITHDRAW' }
    wallet.transactions(filters)
    expect(request.get).toHaveBeenCalledWith('/wallets/me/transactions', { params: filters })
  })

  it.each([
    ['recharge', 'recharges'],
    ['withdraw', 'withdrawals'],
    ['repay', 'repayments'],
  ])('%s 发送金额和请求编号', (method, resource) => {
    const data = { amount: '12.30', requestNo: 'request-1' }
    wallet[method](data)
    expect(request.post).toHaveBeenCalledWith('/wallets/me/' + resource, data)
  })

  it('申请体验 VIP', () => {
    wallet.activateVip()
    expect(request.post).toHaveBeenCalledWith('/wallets/me/vip')
  })
})
