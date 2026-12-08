import { mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'

import MomentsHoldButton from './MomentsHoldButton.vue'
import MomentsInkSwitch from './MomentsInkSwitch.vue'
import MomentsLeafTabs from './MomentsLeafTabs.vue'
import MomentsPlanPicker from './MomentsPlanPicker.vue'
import MomentsStepper from './MomentsStepper.vue'

const options = [
  { value: 1, label: '直接支付' },
  { value: 2, label: '钱包支付' },
]

function mountControl(component, props) {
  const wrapper = mount(component, {
    props: {
      ...props,
      'onUpdate:modelValue': (value) => wrapper.setProps({ modelValue: value }),
    },
  })
  return wrapper
}

afterEach(() => {
  vi.useRealTimers()
})

describe('购物页面交互控件', () => {
  it('数量按钮支持增减，手动输入只提交一次，达到上限后保持原值', async () => {
    const view = mountControl(MomentsStepper, { modelValue: 9, min: 1, max: 10 })
    await view.get('button[aria-label="增加数量"]').trigger('click')
    await view.get('button[aria-label="增加数量"]').trigger('click')
    expect(view.get('input').element.value).toBe('10')
    await view.get('button[aria-label="减少数量"]').trigger('click')
    await view.get('input').setValue('5')
    await view.get('input').trigger('change')
    expect(view.emitted('change')).toEqual([[10], [9], [5]])
  })

  it('分类标签支持点击和方向键切换', async () => {
    const view = mountControl(MomentsLeafTabs, { modelValue: 1, options })
    const tabs = view.findAll('[role="tab"]')
    await tabs[1].trigger('click')
    expect(tabs[1].attributes('aria-selected')).toBe('true')
    await tabs[1].trigger('keydown', { key: 'ArrowLeft' })
    expect(tabs[0].attributes('tabindex')).toBe('0')
    expect(view.emitted('change')).toEqual([[2], [1]])
  })

  it('方案卡保留单选表单字段和原选项值的类型', async () => {
    const view = mountControl(MomentsPlanPicker, { modelValue: 1, options, name: 'paymentMethod' })
    const wallet = view.get('input[name="paymentMethod"][value="2"]')
    await wallet.setValue()
    expect(wallet.element.checked).toBe(true)
    expect(view.emitted('change')).toEqual([[2]])
  })

  it('开关切换时提交布尔值，禁用后不会继续提交', async () => {
    const view = mountControl(MomentsInkSwitch, { modelValue: false, ariaLabel: '默认地址' })
    await view.get('input').setValue(true)
    expect(view.get('input').element.checked).toBe(true)
    await view.setProps({ asButton: true })
    await view.get('button').trigger('click')
    expect(view.get('[role="switch"]').attributes('aria-checked')).toBe('false')
    await view.setProps({ disabled: true })
    await view.get('button').trigger('click')
    expect(view.emitted('change')).toEqual([[true], [false]])
  })

  it('提前松开会取消，按满 850 毫秒只确认一次', async () => {
    vi.useFakeTimers()
    const view = mount(MomentsHoldButton, { slots: { default: '清空' } })
    const button = view.get('button')
    button.element.dispatchEvent(new PointerEvent('pointerdown', { isPrimary: true }))
    await vi.advanceTimersByTimeAsync(600)
    button.element.dispatchEvent(new PointerEvent('pointerup', { isPrimary: true }))
    button.element.dispatchEvent(new MouseEvent('click', { detail: 1 }))
    expect(view.emitted('confirm')).toBeUndefined()
    button.element.dispatchEvent(new PointerEvent('pointerdown', { isPrimary: true }))
    await vi.advanceTimersByTimeAsync(850)
    button.element.dispatchEvent(new PointerEvent('pointerup', { isPrimary: true }))
    button.element.dispatchEvent(new MouseEvent('click', { detail: 1 }))
    expect(view.emitted('confirm')).toHaveLength(1)
    view.unmount()
  })
})
