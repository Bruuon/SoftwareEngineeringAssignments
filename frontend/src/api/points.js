import request from '../utils/request'

export const getPointBalance = () => request.get('/points/balance')
export const getPointTransactions = (params) => request.get('/points/transactions', { params })

const mall = '/points/mall'

export const getPointGoods = () => request.get(mall + '/goods')
export const getPointRedemptions = (params) => request.get(mall + '/redemptions', { params })
export const redeemPointGoods = (payload) => request.post(mall + '/redemptions', payload)

export const getPointSignIn = () => request.get('/points/sign-in')
export const signInForPoints = () => request.post('/points/sign-in')
