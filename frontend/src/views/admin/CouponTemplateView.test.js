import { flushPromises, mount } from '@vue/test-utils'
import { h } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import CouponTemplateView from './CouponTemplateView.vue'

import {
  changeTemplateStatus,
  createCouponTemplate,
  getCouponTemplates,
  triggerCouponRecall,
} from '../../api/coupon'

vi.mock('../../api/coupon', () => ({
  changeTemplateStatus: vi.fn(),
  createCouponTemplate: vi.fn(),
  getCouponTemplates: vi.fn(),
  triggerCouponRecall: vi.fn(),
}))

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
  ElMessageBox: { confirm: vi.fn().mockResolvedValue(true) },
}))

// 模板实体金额是分
const draftTemplate = {
  id: 11,
  name: '满 30 减 12',
  type: 2,
  faceValue: 1200,
  threshold: 3000,
  totalStock: 100,
  remainingStock: 100,
  status: 0,
}

const activeTemplate = { ...draftTemplate, id: 12, name: '生效中的券', status: 1 }

const RowScope = {
  props: ['row'],
  provide() {
    return { row: this.row }
  },
  render() {
    return h('div', { 'data-row': this.row.id }, this.$slots.default())
  },
}

const ElTable = {
  props: ['data'],
  render() {
    return h('div', (this.data || []).map((row) => h(RowScope, { row, key: row.id }, () => this.$slots.default())))
  },
}

const ElTableColumn = {
  inject: ['row'],
  props: ['prop'],
  render() {
    if (this.$slots.default) return h('div', this.$slots.default({ row: this.row }))
    return h('div', this.prop ? String(this.row[this.prop] ?? '') : '')
  },
}

async function mountView() {
  return mount(CouponTemplateView, {
    global: {
      directives: { loading: {} },
      stubs: {
        ElTable,
        ElTableColumn,
        ElTag: { template: '<span><slot /></span>' },
        ElButton: {
          props: ['disabled'],
          emits: ['click'],
          template: '<button :disabled="disabled" @click="$emit(\'click\')"><slot /></button>',
        },
        ElDialog: { template: '<div><slot /><slot name="footer" /></div>' },
        ElForm: { template: '<form @submit.prevent><slot /></form>' },
        ElFormItem: {
          props: ['label'],
          template: '<label :data-label="label"><slot /></label>',
        },
        ElInput: {
          props: ['modelValue'],
          emits: ['update:modelValue'],
          template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />',
        },
        ElInputNumber: {
          props: ['modelValue'],
          emits: ['update:modelValue'],
          template: '<input type="number" :value="modelValue" @input="$emit(\'update:modelValue\', Number($event.target.value))" />',
        },
        ElSelect: {
          props: ['modelValue'],
          emits: ['update:modelValue'],
          template: '<select :value="modelValue" @change="$emit(\'update:modelValue\', Number($event.target.value))"><slot /></select>',
        },
        ElOption: {
          props: ['label', 'value'],
          template: '<option :value="value">{{ label }}</option>',
        },
        ElSwitch: {
          props: ['modelValue'],
          emits: ['update:modelValue'],
          template: '<input type="checkbox" :checked="modelValue" @change="$emit(\'update:modelValue\', $event.target.checked)" />',
        },
      },
    },
  })
}

function button(wrapper, text) {
  return wrapper.findAll('button').find((item) => item.text().includes(text))
}

function fieldInput(wrapper, label) {
  const input = wrapper.find(`label[data-label="${label}"] input, label[data-label="${label}"] select`)
  expect(input.exists()).toBe(true)
  return input
}

describe('CouponTemplateView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getCouponTemplates.mockResolvedValue([draftTemplate, activeTemplate])
  })

  it('lists templates on mount with amounts in yuan', async () => {
    const wrapper = await mountView()
    await flushPromises()

    expect(getCouponTemplates).toHaveBeenCalled()
    expect(wrapper.text()).toContain('满 30 减 12')
    expect(wrapper.text()).toContain('12.00')
    expect(wrapper.text()).toContain('草稿')
    expect(wrapper.text()).toContain('生效中')
  })

  it('activates a draft template', async () => {
    changeTemplateStatus.mockResolvedValue(null)

    const wrapper = await mountView()
    await flushPromises()
    const activate = button(wrapper, '上线')
    expect(activate).toBeTruthy()
    if (!activate) return
    await activate.trigger('click')
    await flushPromises()

    expect(changeTemplateStatus).toHaveBeenCalledWith(11, 1)
  })

  it('pauses and ends an active template', async () => {
    changeTemplateStatus.mockResolvedValue(null)

    const wrapper = await mountView()
    await flushPromises()
    const activeRow = () => wrapper.find('[data-row="12"]')
    const pause = activeRow().findAll('button').find((item) => item.text().includes('暂停'))
    expect(pause).toBeTruthy()
    if (!pause) return
    await pause.trigger('click')
    await flushPromises()
    // 状态变更后列表重新加载，按钮要重新查找
    const end = activeRow().findAll('button').find((item) => item.text().includes('结束'))
    expect(end).toBeTruthy()
    if (!end) return
    await end.trigger('click')
    await flushPromises()

    expect(changeTemplateStatus).toHaveBeenCalledWith(12, 2)
    expect(changeTemplateStatus).toHaveBeenCalledWith(12, 3)
  })

  it('creates a template with amounts in yuan', async () => {
    createCouponTemplate.mockResolvedValue({ id: 13 })

    const wrapper = await mountView()
    await flushPromises()
    const open = button(wrapper, '新建模板')
    expect(open).toBeTruthy()
    if (!open) return
    await open.trigger('click')
    await fieldInput(wrapper, '名称').setValue('满50减20')
    await fieldInput(wrapper, '类型').setValue('2')
    await fieldInput(wrapper, '面额').setValue('20')
    await fieldInput(wrapper, '门槛').setValue('50')
    await fieldInput(wrapper, '总库存').setValue('100')
    await fieldInput(wrapper, '每人限领').setValue('1')
    await fieldInput(wrapper, '领取后有效小时').setValue('72')
    await button(wrapper, '确定').trigger('click')
    await flushPromises()

    expect(createCouponTemplate).toHaveBeenCalledWith(expect.objectContaining({
      name: '满50减20',
      type: 2,
      faceValue: 20,
      threshold: 50,
      totalStock: 100,
      perUserLimit: 1,
      validMode: 2,
      validHours: 72,
    }))
    expect(getCouponTemplates).toHaveBeenCalledTimes(2)
  })

  it('triggers newcomer recall and shows the count', async () => {
    triggerCouponRecall.mockResolvedValue({ recalled: 3 })

    const wrapper = await mountView()
    await flushPromises()
    const recall = button(wrapper, '召回')
    expect(recall).toBeTruthy()
    if (!recall) return
    await recall.trigger('click')
    await flushPromises()

    expect(triggerCouponRecall).toHaveBeenCalled()
    expect(wrapper.text()).toContain('3')
  })

  it('hides threshold for no-threshold coupon', async () => {
    const wrapper = await mountView()
    await flushPromises()
    await button(wrapper, '新建模板').trigger('click')
    await fieldInput(wrapper, '类型').setValue('1')

    expect(wrapper.find('label[data-label="门槛"]').exists()).toBe(false)
  })

  it('submits zero threshold for no-threshold coupon even if edited before', async () => {
    createCouponTemplate.mockResolvedValue({ id: 14 })

    const wrapper = await mountView()
    await flushPromises()
    await button(wrapper, '新建模板').trigger('click')
    await fieldInput(wrapper, '名称').setValue('无门槛 3 元')
    await fieldInput(wrapper, '门槛').setValue('50')
    await fieldInput(wrapper, '类型').setValue('1')
    await fieldInput(wrapper, '面额').setValue('3')
    await button(wrapper, '确定').trigger('click')
    await flushPromises()

    expect(createCouponTemplate).toHaveBeenCalledWith(expect.objectContaining({
      type: 1,
      threshold: 0,
    }))
  })
})
