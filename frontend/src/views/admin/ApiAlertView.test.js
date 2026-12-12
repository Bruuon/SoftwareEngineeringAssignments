import { mount, flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import ApiAlertView from './ApiAlertView.vue'
import * as api from '../../api/alert'

vi.mock('../../api/alert', () => ({
  getRules: vi.fn(), saveRule: vi.fn(), changeRuleStatus: vi.fn(), removeRule: vi.fn(),
  listEvents: vi.fn(), ackEvent: vi.fn(), getOverview: vi.fn(), evaluateNow: vi.fn(),
}))

const rules = [{
  id: 1,
  name: '下单接口错误率',
  metric: 'ERROR_RATE',
  endpointPattern: '/api/v1/orders/**',
  threshold: 5,
  windowSeconds: 60,
  silenceSeconds: 300,
  severity: 'CRITICAL',
  channels: 'LOG',
  enabled: true,
}]
const events = [{
  id: 5,
  ruleName: '下单接口错误率',
  endpoint: 'GET /api/v1/orders/{id}',
  severity: 'CRITICAL',
  message: '错误率为 12.50%',
  status: 'OPEN',
  notified: true,
  createdAt: '2026-12-10T03:00:00',
}]

beforeEach(() => {
  vi.clearAllMocks()
  api.getRules.mockResolvedValue(rules)
  api.getOverview.mockResolvedValue({ total: 6, open: 2, acknowledged: 4, latest: [] })
  api.listEvents.mockResolvedValue({ records: events, total: 1 })
  api.evaluateNow.mockResolvedValue(3)
})

it('展示概览并确认告警', async () => {
  const view = mount(ApiAlertView)
  await flushPromises()

  expect(view.get('[data-stat="total"]').text()).toBe('6')
  expect(view.get('[data-stat="open"]').text()).toBe('2')
  expect(view.text()).toContain('错误率为 12.50%')

  await view.get('[data-action="ack"]').trigger('click')
  await flushPromises()
  expect(api.ackEvent).toHaveBeenCalledWith(5)
})

it('新建规则时把数字字段转成数字', async () => {
  const view = mount(ApiAlertView)
  await flushPromises()

  await view.get('input[name="name"]').setValue('支付接口错误数')
  await view.get('select[name="metric"]').setValue('ERROR_COUNT')
  await view.get('input[name="threshold"]').setValue('8')
  await view.get('input[name="windowSeconds"]').setValue('120')
  await view.get('form[data-form="rule"]').trigger('submit')
  await flushPromises()

  expect(api.saveRule).toHaveBeenCalledWith(null, expect.objectContaining({
    name: '支付接口错误数',
    metric: 'ERROR_COUNT',
    threshold: 8,
    windowSeconds: 120,
    severity: 'WARNING',
    channels: 'LOG',
  }))
})

it('编辑、启停与删除规则', async () => {
  const view = mount(ApiAlertView)
  await flushPromises()

  await view.get('[data-action="edit-rule"]').trigger('click')
  await view.get('input[name="threshold"]').setValue('9')
  await view.get('form[data-form="rule"]').trigger('submit')
  expect(api.saveRule).toHaveBeenCalledWith(1, expect.objectContaining({ threshold: 9 }))

  await flushPromises()
  await view.get('[data-action="toggle-rule"]').trigger('click')
  expect(api.changeRuleStatus).toHaveBeenCalledWith(1, false)

  await flushPromises()
  await view.get('[data-action="remove-rule"]').trigger('click')
  expect(api.removeRule).toHaveBeenCalledWith(1)
})

it('手动评估提示新增条数', async () => {
  const view = mount(ApiAlertView)
  await flushPromises()

  await view.get('[data-action="evaluate"]').trigger('click')
  await flushPromises()

  expect(api.evaluateNow).toHaveBeenCalledOnce()
  expect(view.text()).toContain('本次评估新增 3 条告警')
})
