import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import router from '../../router'
import { getPointRules, savePointRule, setPointRuleEnabled } from '../../api/pointRules'
import PointRuleView from './PointRuleView.vue'

vi.mock('../../api/pointRules', () => ({
  getPointRules: vi.fn(),
  savePointRule: vi.fn(),
  setPointRuleEnabled: vi.fn(),
}))

const activeRule = {
  id: 8, name: '订单奖励', ruleType: 'EARN', channel: 'ORDER', earnType: 'RATIO',
  ratio: 1, validDays: 365, minOrderAmount: 0, enabled: true,
}

function button(view, name) {
  const control = view.findAll('button').find((item) => item.text() === name)
  expect(control).toBeTruthy()
  return control
}

describe('积分规则管理', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    getPointRules.mockResolvedValue([activeRule])
  })

  it('从管理员路由打开积分规则并列出当前规则', async () => {
    const match = router.resolve('/admin/point-rules').matched.at(-1)
    expect(match?.path).toBe('/admin/point-rules')
    expect((await match.components.default()).default).toBe(PointRuleView)

    const view = mount(PointRuleView)
    await flushPromises()
    expect(view.text()).toContain('订单奖励')
    expect(view.text()).toContain('启用')
  })

  it('新增抵扣规则时只发送该类型使用的参数及生效日期', async () => {
    savePointRule.mockResolvedValue({ id: 9 })
    const view = mount(PointRuleView)
    await flushPromises()

    expect(view.find('select[name="ruleType"]').exists()).toBe(true)
    await view.get('select[name="ruleType"]').setValue('DEDUCT')
    await view.get('input[name="name"]').setValue('节日抵扣')
    await view.get('input[name="pointsPerYuan"]').setValue(120)
    await view.get('input[name="maxDeductRatio"]').setValue(0.35)
    await view.get('input[name="effectiveFrom"]').setValue('2026-12-16')
    await view.get('form').trigger('submit')
    await flushPromises()

    const [id, payload] = savePointRule.mock.calls[0]
    expect(id).toBeNull()
    expect(payload).toMatchObject({
      name: '节日抵扣', ruleType: 'DEDUCT', channel: 'ORDER',
      pointsPerYuan: 120, maxDeductRatio: 0.35, effectiveFrom: '2026-12-16',
    })
    expect(payload.ratio).toBeUndefined()
    expect(payload.fixedPoints).toBeUndefined()
    expect(getPointRules).toHaveBeenCalledTimes(2)
  })

  it('编辑比例和停用规则后重新加载列表', async () => {
    savePointRule.mockResolvedValue({ id: 8 })
    setPointRuleEnabled.mockResolvedValue(null)
    const view = mount(PointRuleView)
    await flushPromises()

    await button(view, '编辑').trigger('click')
    await view.get('input[name="ratio"]').setValue(2)
    await view.get('form').trigger('submit')
    await flushPromises()

    expect(savePointRule).toHaveBeenCalledWith(8, expect.objectContaining({ ratio: 2, enabled: true }))
    await button(view, '停用').trigger('click')
    await flushPromises()

    expect(setPointRuleEnabled).toHaveBeenCalledWith(8, false)
    expect(getPointRules).toHaveBeenCalledTimes(3)
  })

  it('保存失败时显示反馈并保留规则表单', async () => {
    savePointRule.mockRejectedValue(new Error('规则生效日期不正确'))
    const view = mount(PointRuleView)
    await flushPromises()

    expect(view.find('input[name="name"]').exists()).toBe(true)
    await view.get('input[name="name"]').setValue('待保存规则')
    await view.get('form').trigger('submit')
    await flushPromises()

    expect(view.get('[role="alert"]').text()).toContain('规则生效日期不正确')
    expect(view.get('input[name="name"]').element.value).toBe('待保存规则')
  })
})
