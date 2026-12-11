import request from '@/utils/request'

export const login = (data) => request.post('/auth/login', data)

export const changePassword = (data) => request.put('/auth/password', data)
