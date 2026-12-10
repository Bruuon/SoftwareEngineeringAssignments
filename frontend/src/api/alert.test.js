import { describe, expect, it, vi } from 'vitest'
import * as alert from './alert'
import request from '../utils/request'

vi.mock('../utils/request', () => ({
  default: { get: vi.fn(), post: vi.fn(), put: vi.fn(), patch: vi.fn(), delete: vi.fn() },
}))

describe('接口告警请求', () => {
  it('读取规则、事件与概览', () => {
    alert.getRules()
    expect(request.get).toHaveBeenCalledWith('/admin/api-alerts/rules')
    const filters = { page: 2, severity: 'CRITICAL' }
    alert.listEvents(filters)
    expect(request.get).toHaveBeenCalledWith('/admin/api-alerts/events', { params: filters })
    alert.getOverview()
    expect(request.get).toHaveBeenCalledWith('/admin/api-alerts/overview')
  })

  it('新增与编辑规则', () => {
    const data = { name: '下单接口错误率' }
    alert.saveRule(null, data)
    expect(request.post).toHaveBeenCalledWith('/admin/api-alerts/rules', data)
    alert.saveRule(3, data)
    expect(request.put).toHaveBeenCalledWith('/admin/api-alerts/rules/3', data)
  })

  it('启停、删除规则并确认事件', () => {
    alert.changeRuleStatus(1, false)
    expect(request.patch).toHaveBeenCalledWith('/admin/api-alerts/rules/1/status', { enabled: false })
    alert.removeRule(1)
    expect(request.delete).toHaveBeenCalledWith('/admin/api-alerts/rules/1')
    alert.ackEvent(5)
    expect(request.patch).toHaveBeenCalledWith('/admin/api-alerts/events/5/ack')
  })

  it('手动触发评估', () => {
    alert.evaluateNow()
    expect(request.post).toHaveBeenCalledWith('/admin/api-alerts/evaluate')
  })
})
