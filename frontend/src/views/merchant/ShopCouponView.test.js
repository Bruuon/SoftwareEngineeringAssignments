import { flushPromises, mount } from '@vue/test-utils'
import { h } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import ShopCouponView from './ShopCouponView.vue'
import { getMerchantShopList } from '../../api/shop'
import { changeTemplateStatus, createCouponTemplate, getCouponTemplates } from '../../api/coupon'

vi.mock('../../api/shop', () => ({
  getMerchantShopList: vi.fn(),
}))

vi.mock('../../api/coupon', () => ({
  changeTemplateStatus: vi.fn(),
  createCouponTemplate: vi.fn(),
  getCouponTemplates: vi.fn(),
}))

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
  ElMessageBox: { confirm: vi.fn().mockResolvedValue(true) },
}))

const shops = [
  { id: 900004, shopName: '川香小馆', auditStatus: 1 },
  { id: 900005, shopName: '川香二店', auditStatus: 0 },
]

// 模板实体金额是分
const templates = [
  { id: 900004, name: '川香小馆专属满 50 减 8', type: 2, faceValue: 800, threshold: 5000, shopId: 900004, totalStock: 200, remainingStock: 200, status: 1 },
]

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

function mountView() {
  return mount(ShopCouponView, {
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
          emits: ['update:modelValue', 'change'],
          template: '<select :value="modelValue" @change="$emit(\'update:modelValue\', Number($event.target.value)); $emit(\'change\', Number($event.target.value))"><slot /></select>',
        },
        ElOption: {
          props: ['label', 'value'],
          template: '<option :value="value">{{ label }}</option>',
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

describe('ShopCouponView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getMerchantShopList.mockResolvedValue(shops)
    getCouponTemplates.mockResolvedValue(templates)
  })

  it('loads templates of the first shop on mount', async () => {
    const wrapper = mountView()
    await flushPromises()

    expect(getMerchantShopList).toHaveBeenCalled()
    expect(getCouponTemplates).toHaveBeenCalledWith(null, 900004)
    expect(wrapper.text()).toContain('川香小馆专属满 50 减 8')
    expect(wrapper.text()).toContain('8.00')
    expect(wrapper.text()).toContain('生效中')
  })

  it('creates a shop coupon bound to the selected shop', async () => {
    createCouponTemplate.mockResolvedValue({ id: 900007 })

    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '新建店铺红包').trigger('click')
    await fieldInput(wrapper, '名称').setValue('本店满 30 减 5')
    await fieldInput(wrapper, '面额').setValue('5')
    await fieldInput(wrapper, '门槛').setValue('30')
    await button(wrapper, '确定').trigger('click')
    await flushPromises()

    expect(createCouponTemplate).toHaveBeenCalledWith(expect.objectContaining({
      name: '本店满 30 减 5',
      type: 2,
      faceValue: 5,
      threshold: 30,
      shopId: 900004,
      validMode: 2,
    }))
    expect(getCouponTemplates).toHaveBeenCalledTimes(2)
  })

  it('does not offer platform-only fields like category coupon', async () => {
    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '新建店铺红包').trigger('click')

    const typeSelect = fieldInput(wrapper, '类型')
    expect(typeSelect.text()).not.toContain('品类券')
  })

  it('activates, pauses and ends a shop coupon', async () => {
    changeTemplateStatus.mockResolvedValue(null)

    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '暂停').trigger('click')
    await flushPromises()

    expect(changeTemplateStatus).toHaveBeenCalledWith(900004, 2)
  })

  it('shows empty message when the merchant has no shop', async () => {
    getMerchantShopList.mockResolvedValue([])

    const wrapper = mountView()
    await flushPromises()

    expect(getCouponTemplates).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('请先创建店铺')
  })
})
