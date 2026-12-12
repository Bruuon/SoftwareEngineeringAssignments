import request from '../utils/request'

const rules = '/admin/point-rules'

export const getPointRules = () => request.get(rules)
export const savePointRule = (id, payload) =>
  id === null ? request.post(rules, payload) : request.put(`${rules}/${id}`, payload)
export const setPointRuleEnabled = (id, enabled) =>
  request.patch(`${rules}/${id}/status`, { enabled })
