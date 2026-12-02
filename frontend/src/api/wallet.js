import request from '../utils/request'

const mine = '/wallets/me'

export const getWallet = () => request.get(mine)
export const transactions = (params) => request.get(mine + '/transactions', { params })
export const recharge = (data) => request.post(mine + '/recharges', data)
export const withdraw = (data) => request.post(mine + '/withdrawals', data)
export const activateVip = () => request.post(mine + '/vip')
export const repay = (data) => request.post(mine + '/repayments', data)

const admin = '/admin/wallets'
const rules = '/admin/wallet-rules'

export const getRules = () => request.get(rules)
export const saveRule = (id, data) => id == null
  ? request.post(rules, data)
  : request.put(rules + '/' + id, data)
export const changeRuleStatus = (id, enabled) => request.patch(rules + '/' + id + '/status', { enabled })
export const listWallets = (params) => request.get(admin, { params })
export const adjustLimit = (id, limit) => request.patch(admin + '/' + id + '/overdraft-limit', { limit })
export const accrueInterest = () => request.post(admin + '/accrue-interest')
