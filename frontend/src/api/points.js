import request from '../utils/request'

export const getPointBalance = () => request.get('/points/balance')
export const getPointTransactions = (params) => request.get('/points/transactions', { params })

export const getPointGoods = () => {}
export const getPointRedemptions = () => {}
export const redeemPointGoods = () => {}
