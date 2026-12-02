import request from '../utils/request'

const mine = '/wallets/me'

export const getWallet = () => request.get(mine)
export const transactions = (params) => request.get(mine + '/transactions', { params })
export const recharge = (data) => request.post(mine + '/recharges', data)
export const withdraw = (data) => request.post(mine + '/withdrawals', data)
export const activateVip = () => request.post(mine + '/vip')
export const repay = (data) => request.post(mine + '/repayments', data)

export function getRules() {
  throw new Error('TODO')
}

export function saveRule() {
  throw new Error('TODO')
}

export function changeRuleStatus() {
  throw new Error('TODO')
}

export function listWallets() {
  throw new Error('TODO')
}

export function adjustLimit() {
  throw new Error('TODO')
}

export function accrueInterest() {
  throw new Error('TODO')
}
