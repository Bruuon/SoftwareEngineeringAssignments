import request from '../utils/request'

export const createAddress = (data) => request.post('/addresses', data)

export const getAddresses = () => request.get('/addresses')

export const getAddressDetail = (id) => request.get(`/addresses/${id}`)

export const updateAddress = (id, data) => request.patch(`/addresses/${id}`, data)

export const deleteAddress = (id) => request.delete(`/addresses/${id}`)

export const setDefaultAddress = (id) => request.put(`/addresses/${id}/default`)
