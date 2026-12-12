import request from '../utils/request'

export const getPointBalance = () => request.get('/points/balance')
export const getPointTransactions = (params) => request.get('/points/transactions', { params })
