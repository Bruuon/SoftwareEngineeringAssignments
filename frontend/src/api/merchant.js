import request from '@/utils/request'

export const registerMerchant = (data) => request.post('/merchants', data)