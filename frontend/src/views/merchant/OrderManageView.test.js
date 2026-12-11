import { flushPromises, mount } from '@vue/test-utils'
import { h } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import OrderManageView from './OrderManageView.vue'
import request from '../../utils/request'
import { getMerchantShopList } from '../../api/shop'

vi.mock('../../utils/request', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
  },
}))

vi.mock('../../api/shop', () => ({
  getMerchantShopList: vi.fn(),
}))

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn() },
}))

vi.mock('vue-router', () => ({ useRoute: () => ({ query: {} }) }))

const shops = [{ id: 800001, shopName: '演示轻食店' }]
const orders = {
  records: [
    { id: 1, orderNo: 'ORD1', consignee: '张三', amount: 36, status: 2, createdAt: '2026-09-15 10:00:00' },
    { id: 2, orderNo: 'ORD2', consignee: '李四', amount: 20, status: 6, createdAt: '2026-09-15 11:00:00' },
  ],
}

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
  props: ['prop'],
  render() {
    if (this.$slots.default) return h('div', this.$slots.default({ row: this.row }))
    return h('div', this.prop ? String(this.row[this.prop] ?? '') : '')
  },
}

function mountView() {
  return mount(OrderManageView, {
    global: {
      directives: { loading: {} },
      stubs: {
        RouterLink: { name: 'RouterLink', props: ['to'], template: '<a><slot /></a>' },
        ElTable,
        ElTableColumn,
        ElTag: { template: '<span><slot /></span>' },
        ElIcon: { template: '<span><slot /></span>' },
        Search: { template: '<span />' },
        ElInput: {
          props: ['modelValue'],
          emits: ['update:modelValue'],
          template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />',
        },
        ElButton: {
          template: '<button @click="$emit(\'click\')"><slot /></button>',
        },
        ElSelect: {
          props: ['modelValue'],
          emits: ['update:modelValue', 'change'],
          template: '<select :value="modelValue ?? \'\'" @change="$emit(\'update:modelValue\', Number($event.target.value)); $emit(\'change\', Number($event.target.value))"><slot /></select>',
        },
        ElOption: {
          props: ['label', 'value'],
          template: '<option :value="value">{{ label }}</option>',
        },
      },
    },
  })
}

describe('OrderManageView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getMerchantShopList.mockResolvedValue(shops)
    request.get.mockResolvedValue(orders)
  })

  it('shows merchant order statuses as Chinese text and handles unknown values', async () => {
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('待派送')
    expect(wrapper.text()).toContain('未知状态（6）')
    expect(wrapper.text()).not.toContain('状态：2')
  })

  it('puts every refund tag immediately after the fulfilment tag and removes completion after refund', async () => {
    request.get.mockResolvedValue({ records: [
      { ...orders.records[0], status: 3, refundStatus: 'MERCHANT_PENDING' },
      { ...orders.records[1], status: 3, refundStatus: 'REFUNDED' },
    ] })
    const wrapper = mountView()
    await flushPromises()

    const statuses = wrapper.findAll('.merchant-order-status')
    expect(Array.from(statuses[0].element.children).map((tag) => tag.textContent.trim())).toEqual(['已派送', '待售后'])
    expect(Array.from(statuses[1].element.children).map((tag) => tag.textContent.trim())).toEqual(['已派送', '已退款'])
    expect(wrapper.findAll('button').filter((button) => button.text() === '完成')).toHaveLength(1)
    expect(wrapper.findAll('.merchant-refund-link').map((link) => link.text())).toEqual(['处理退款', '查看退款记录'])
    expect(wrapper.findAllComponents({ name: 'RouterLink' })[0].props('to')).toMatchObject({
      name: 'merchant-refund', params: { id: 1 }, query: { shopId: 800001 },
    })
  })
})
