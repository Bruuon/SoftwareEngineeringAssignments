import request from '../utils/request'

const base = '/admin/api-alerts'

export const getRules = () => request.get(base + '/rules')
export const saveRule = (id, data) => id == null
  ? request.post(base + '/rules', data)
  : request.put(base + '/rules/' + id, data)
export const changeRuleStatus = (id, enabled) => request.patch(base + '/rules/' + id + '/status', { enabled })
export const removeRule = (id) => request.delete(base + '/rules/' + id)
export const listEvents = (params) => request.get(base + '/events', { params })
export const ackEvent = (id) => request.patch(base + '/events/' + id + '/ack')
export const getOverview = () => request.get(base + '/overview')
export const evaluateNow = () => request.post(base + '/evaluate')
