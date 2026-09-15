import { flushPromises, mount } from '@vue/test-utils'
import { h } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import SetmealManageView from './SetmealManageView.vue'
import { getMerchantShopList } from '../../api/shop'
import { getCategories, getProducts } from '../../api/customerShop'
import {
  createSetmeal,
  deleteSetmeal,
  getSetmeals,
  updateSetmeal,
} from '../../api/setmeal'

const { messageError } = vi.hoisted(() => ({ messageError: vi.fn() }))

vi.mock('../../api/shop', () => ({
  getMerchantShopList: vi.fn(),
}))

vi.mock('../../api/customerShop', () => ({
  getCategories: vi.fn(),
  getProducts: vi.fn(),
}))

vi.mock('../../api/setmeal', () => ({
  createSetmeal: vi.fn(),
  deleteSetmeal: vi.fn(),
  getSetmeals: vi.fn(),
  updateSetmeal: vi.fn(),
}))

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: messageError, warning: vi.fn() },
  ElMessageBox: { confirm: vi.fn().mockResolvedValue(true) },
}))

const shops = [{ id: 800001, shopName: '演示轻食店', auditStatus: 1 }]
const categories = [{ id: 12, name: '超值套餐', type: 2 }]
const dishes = { records: [{ id: 1, name: '招牌牛肉饭', price: 18 }, { id: 2, name: '例汤', price: 5 }], total: 2 }
const setmeals = {
  records: [
    {
      id: 700001,
      shopId: 800001,
      categoryId: 12,
      name: '双人套餐',
      price: 39.9,
      status: 1,
      dishes: [{ dishId: 1, dishName: '招牌牛肉饭', copies: 2 }],
    },
  ],
  total: 1,
}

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
  return mount(SetmealManageView, {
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

function field(wrapper, label) {
  const input = wrapper.find(`label[data-label="${label}"] input, label[data-label="${label}"] select`)
  expect(input.exists()).toBe(true)
  return input
}

describe('SetmealManageView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getMerchantShopList.mockResolvedValue(shops)
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(dishes)
    getSetmeals.mockResolvedValue(setmeals)
  })

  it('loads setmeals of the first shop on mount', async () => {
    mountView()
    await flushPromises()

    expect(getMerchantShopList).toHaveBeenCalled()
    expect(getCategories).toHaveBeenCalledWith(800001, 2)
    expect(getProducts).toHaveBeenCalledWith(800001, { page: 1, pageSize: 100 })
    expect(getSetmeals).toHaveBeenCalledWith(800001, { page: 1, pageSize: 50 })
    expect(getProducts).not.toHaveBeenCalledWith(800001, expect.objectContaining({ pageSize: 200 }))
    expect(getCategories).toHaveBeenCalledWith(800001, 2)
  })

  it('shows the real helper request error instead of silently falling back to empty data', async () => {
    getProducts.mockRejectedValue(new Error('pageSize 必须在 1 到 100 之间，实际为 200'))

    mountView()
    await flushPromises()

    expect(messageError).toHaveBeenCalledWith('pageSize 必须在 1 到 100 之间，实际为 200')
  })

  it('shows setmeal name, price, category, status and dish count', async () => {
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('双人套餐')
    expect(wrapper.text()).toContain('39.9')
    expect(wrapper.text()).toContain('超值套餐')
    expect(wrapper.text()).toContain('起售')
    expect(wrapper.text()).toContain('招牌牛肉饭 ×2')
  })

  it('creates a setmeal with dishes', async () => {
    createSetmeal.mockResolvedValue({ id: 700002 })

    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '新建套餐').trigger('click')
    await field(wrapper, '套餐名称').setValue('单人套餐')
    await field(wrapper, '分类').setValue('12')
    await field(wrapper, '售价').setValue('23')
    await button(wrapper, '添加菜品').trigger('click')
    const dishSelect = wrapper.find('select[data-role="dish"]')
    const copiesInput = wrapper.find('input[data-role="copies"]')
    expect(dishSelect.exists()).toBe(true)
    expect(copiesInput.exists()).toBe(true)
    if (!dishSelect.exists() || !copiesInput.exists()) return
    await dishSelect.setValue('2')
    await copiesInput.setValue('3')
    await button(wrapper, '确定').trigger('click')
    await flushPromises()

    expect(createSetmeal).toHaveBeenCalledWith(800001, expect.objectContaining({
      name: '单人套餐',
      categoryId: 12,
      price: 23,
      dishes: [{ dishId: 2, copies: 3 }],
    }))
    expect(getSetmeals).toHaveBeenCalledTimes(2)
  })

  it('does not create a setmeal without dishes', async () => {
    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '新建套餐').trigger('click')
    await field(wrapper, '套餐名称').setValue('空套餐')
    await field(wrapper, '分类').setValue('12')
    await field(wrapper, '售价').setValue('10')
    await button(wrapper, '确定').trigger('click')
    await flushPromises()

    expect(createSetmeal).not.toHaveBeenCalled()
  })

  it('prefills the dialog when editing and patches on submit', async () => {
    updateSetmeal.mockResolvedValue({})

    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '修改').trigger('click')

    expect(field(wrapper, '套餐名称').element.value).toBe('双人套餐')
    expect(wrapper.find('select[data-role="dish"]').element.value).toBe('1')
    expect(wrapper.find('input[data-role="copies"]').element.value).toBe('2')

    await field(wrapper, '售价').setValue('45')
    await button(wrapper, '确定').trigger('click')
    await flushPromises()

    expect(updateSetmeal).toHaveBeenCalledWith(700001, expect.objectContaining({
      name: '双人套餐',
      price: 45,
      dishes: [{ dishId: 1, copies: 2 }],
    }))
  })

  it('toggles sale status', async () => {
    updateSetmeal.mockResolvedValue({})

    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '停售').trigger('click')
    await flushPromises()

    expect(updateSetmeal).toHaveBeenCalledWith(700001, { status: 0 })
  })

  it('deletes a setmeal after confirm', async () => {
    deleteSetmeal.mockResolvedValue(null)

    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '删除').trigger('click')
    await flushPromises()

    expect(deleteSetmeal).toHaveBeenCalledWith(700001)
    expect(getSetmeals).toHaveBeenCalledTimes(2)
  })

  it('shows empty message when the merchant has no shop', async () => {
    getMerchantShopList.mockResolvedValue([])

    const wrapper = mountView()
    await flushPromises()

    expect(getSetmeals).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('请先创建店铺')
  })

  it('loads dish options within the backend page size limit', async () => {
    mountView()
    await flushPromises()

    const params = getProducts.mock.calls[0][1]
    expect(params.pageSize).toBeLessThanOrEqual(100)
  })
})
