import { flushPromises, mount } from '@vue/test-utils'
import { h } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import ShopManageView from './ShopManageView.vue'
import { createShop, getMerchantShopList, openShop, updateShop } from '../../api/shop'

vi.mock('../../api/shop', () => ({
  getMerchantShopList: vi.fn(),
  createShop: vi.fn(),
  updateShop: vi.fn(),
  closeShop: vi.fn(),
  openShop: vi.fn(),
}))

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn() },
  ElMessageBox: { confirm: vi.fn() },
}))

const shops = [
  {
    id: 800001,
    shopName: '演示轻食店',
    address: '世纪大道100号',
    phone: '13900000001',
    auditStatus: 1,
    businessStatus: 1,
    minOrderAmount: 20,
    deliveryFee: 3,
  },
]

// el-table 的列插槽拿不到 row，这里用 provide/inject 把每行数据递给列
const RowScope = {
  props: ['row'],
  provide() {
    return { row: this.row }
  },
  render() {
    return h('div', this.$slots.default())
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
  render() {
    return h('div', this.$slots.default ? this.$slots.default({ row: this.row }) : null)
  },
}

function mountView() {
  return mount(ShopManageView, {
    global: {
      directives: { loading: {} },
      stubs: {
        ElTable,
        ElTableColumn,
        ShopLocationPicker: {
          emits: ['select'],
          template: `<button type="button"
            @click="$emit('select', { longitude: 113.327, latitude: 23.129 })">选定地图位置</button>`,
        },
        ElTag: { template: '<span><slot /></span>' },
        ElButton: { emits: ['click'], template: '<button @click="$emit(\'click\')"><slot /></button>' },
        ElDialog: { template: '<div><slot /><slot name="footer" /></div>' },
        // 页面会调 formRef.validate / clearValidate，stub 要有这两个方法
        ElForm: {
          template: '<form @submit.prevent><slot /></form>',
          methods: { validate: () => Promise.resolve(true), clearValidate: () => {} },
        },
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
      },
    },
  })
}

function fieldInput(wrapper, label) {
  const input = wrapper.find(`label[data-label="${label}"] input`)
  expect(input.exists()).toBe(true)
  return input
}

function button(wrapper, text) {
  const found = wrapper.findAll('button').find((item) => item.text().includes(text))
  expect(found).toBeTruthy()
  return found
}

describe('ShopManageView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getMerchantShopList.mockResolvedValue(shops)
  })

  it('shows min order amount and delivery fee fields in dialog', async () => {
    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '创建店铺').trigger('click')

    expect(wrapper.find('label[data-label="起送价"] input').exists()).toBe(true)
    expect(wrapper.find('label[data-label="配送费"] input').exists()).toBe(true)
  })

  it('prefills fee fields when editing', async () => {
    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '修改').trigger('click')

    expect(fieldInput(wrapper, '起送价').element.value).toBe('20')
    expect(fieldInput(wrapper, '配送费').element.value).toBe('3')
  })

  it('allows an approved resting shop to start business', async () => {
    getMerchantShopList.mockResolvedValue([{ ...shops[0], businessStatus: 0 }])
    const wrapper = mountView()
    await flushPromises()

    await button(wrapper, '开始营业').trigger('click')
    await flushPromises()

    expect(openShop).toHaveBeenCalledWith(800001)
  })

  it('submits min order amount and delivery fee on update', async () => {
    updateShop.mockResolvedValue({})

    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '修改').trigger('click')
    await fieldInput(wrapper, '起送价').setValue('25')
    await fieldInput(wrapper, '配送费').setValue('4')
    await button(wrapper, '确定').trigger('click')
    await flushPromises()

    expect(updateShop).toHaveBeenCalledWith(800001, expect.objectContaining({
      minOrderAmount: 25,
      deliveryFee: 4,
    }))
    expect(updateShop.mock.calls[0][1]).not.toHaveProperty('longitude')
    expect(updateShop.mock.calls[0][1]).not.toHaveProperty('address')
  })

  it('requires a confirmed map point when creating a shop and submits both coordinates', async () => {
    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '创建店铺').trigger('click')
    await fieldInput(wrapper, '店铺名称').setValue('新店')
    await fieldInput(wrapper, '地址').setValue('新地址')
    await fieldInput(wrapper, '联系电话').setValue('13900000002')
    await button(wrapper, '确定').trigger('click')
    await flushPromises()
    expect(createShop).not.toHaveBeenCalled()

    await button(wrapper, '选定地图位置').trigger('click')
    await button(wrapper, '确定').trigger('click')
    await flushPromises()
    expect(createShop).toHaveBeenCalledWith({
      shopName: '新店',
      address: '新地址',
      longitude: 113.327,
      latitude: 23.129,
      phone: '13900000002',
    })
  })

  it('requires the point to be confirmed again if the address is edited', async () => {
    const wrapper = mountView()
    await flushPromises()
    await button(wrapper, '修改').trigger('click')
    await button(wrapper, '选定地图位置').trigger('click')
    await fieldInput(wrapper, '地址').setValue('更新地址')
    await button(wrapper, '确定').trigger('click')
    await flushPromises()
    expect(updateShop).not.toHaveBeenCalled()

    await button(wrapper, '选定地图位置').trigger('click')
    await button(wrapper, '确定').trigger('click')
    await flushPromises()
    expect(updateShop).toHaveBeenCalledWith(800001, expect.objectContaining({
      address: '更新地址',
      longitude: 113.327,
      latitude: 23.129,
    }))
  })
})
