import request from '../utils/request'

const mine = '/wallets/me'

export const getWallet = () => request.get(mine)
export const transactions = (params) => request.get(mine + '/transactions', { params })
export const recharge = (data) => request.post(mine + '/recharges', data)
export const withdraw = (data) => request.post(mine + '/withdrawals', data)
export const activateVip = () => request.post(mine + '/vip')
export const repay = (data) => request.post(mine + '/repayments', data)
