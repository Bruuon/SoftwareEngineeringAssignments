import request from '@/utils/request'

export const register = (data) => request.post('/users', data)
export const getCurrentUser = () => request.get('/users/me')
export const updateCurrentUser = (data) => request.patch('/users/me', data)