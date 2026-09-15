import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import AddressView from './AddressView.vue'
import {
  createAddress,
  deleteAddress,
  getAddresses,
  setDefaultAddress,
} from '../../api/address'

vi.mock('../../api/address', () => ({
  createAddress: vi.fn(),
  deleteAddress: vi.fn(),
  getAddresses: vi.fn(),
  setDefaultAddress: vi.fn(),
}))

const addresses = [
  {
    id: 900001,
    consignee: '张三',
    phone: '13900000001',
    region: '上海市浦东新区',
    addressDetail: '世纪大道100号',
    label: '公司',
    isDefault: 1,
  },
  {
    id: 900002,
    consignee: '李四',
    phone: '13900000002',
    region: '杭州市西湖区',
    addressDetail: '文三路200号',
    label: '家',
    isDefault: 0,
  },
]

function mountView() {
  return mount(AddressView, {
    global: {
      stubs: {
        ElButton: {
          props: ['disabled'],
          template: '<button :disabled="disabled" @click="$emit(\'click\')"><slot /></button>',
        },
        ElCard: { template: '<section><slot /></section>' },
        ElCheckbox: {
          props: ['modelValue'],
          emits: ['update:modelValue'],
          template: '<label><input type="checkbox" :checked="modelValue" @change="$emit(\'update:modelValue\', $event.target.checked)" /><slot /></label>',
        },
        ElInput: {
          props: ['modelValue', 'placeholder'],
          emits: ['update:modelValue'],
          template: '<input :placeholder="placeholder" :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />',
        },
        ElEmpty: { template: '<div>暂无地址</div>' },
        ElForm: { template: '<form @submit.prevent><slot /></form>' },
        ElFormItem: { template: '<label><slot /></label>' },
      },
      mocks: {
        $router: {
          back: vi.fn(),
        },
      },
    },
  })
}

async function setInput(wrapper, placeholder, value) {
  const input = wrapper.find(`input[placeholder="${placeholder}"]`)
  expect(input.exists()).toBe(true)
  await input.setValue(value)
}

function buttonByText(wrapper, text) {
  const button = wrapper.findAll('button').find((item) => item.text().includes(text))
  expect(button).toBeTruthy()
  return button
}

describe('AddressView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('loads addresses on mount', async () => {
    getAddresses.mockResolvedValue(addresses)

    mountView()
    await flushPromises()

    expect(getAddresses).toHaveBeenCalled()
  })

  it('shows address list', async () => {
    getAddresses.mockResolvedValue(addresses)

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('张三')
    expect(wrapper.text()).toContain('13900000001')
    expect(wrapper.text()).toContain('上海市浦东新区')
    expect(wrapper.text()).toContain('世纪大道100号')
    expect(wrapper.text()).toContain('默认')
  })

  it('shows empty and failure states', async () => {
    getAddresses.mockResolvedValueOnce([])

    const emptyWrapper = mountView()
    await flushPromises()

    expect(emptyWrapper.text()).toContain('暂无地址')

    getAddresses.mockRejectedValueOnce(new Error('地址加载失败'))

    const errorWrapper = mountView()
    await flushPromises()

    expect(errorWrapper.text()).toContain('地址加载失败')
  })

  it('creates an address and reloads addresses after success', async () => {
    getAddresses.mockResolvedValue(addresses)
    createAddress.mockResolvedValue({ id: 900003 })

    const wrapper = mountView()
    await flushPromises()
    getAddresses.mockClear()

    await setInput(wrapper, '收货人', '王五')
    await setInput(wrapper, '请输入 11 位手机号', '13900000003')
    await setInput(wrapper, '所在地区', '深圳市南山区')
    await setInput(wrapper, '详细地址', '科技园300号')
    await setInput(wrapper, '标签', '学校')
    await buttonByText(wrapper, '保存地址').trigger('click')
    await flushPromises()

    expect(createAddress).toHaveBeenCalledWith({
      consignee: '王五',
      phone: '13900000003',
      region: '深圳市南山区',
      addressDetail: '科技园300号',
      label: '学校',
      isDefault: 0,
    })
    expect(getAddresses).toHaveBeenCalledTimes(1)
  })

  it('sets default address and reloads addresses after success', async () => {
    getAddresses.mockResolvedValue(addresses)
    setDefaultAddress.mockResolvedValue({})

    const wrapper = mountView()
    await flushPromises()
    getAddresses.mockClear()

    await buttonByText(wrapper, '设为默认').trigger('click')
    await flushPromises()

    expect(setDefaultAddress).toHaveBeenCalledWith(900002)
    expect(getAddresses).toHaveBeenCalledTimes(1)
  })

  it('deletes an address and reloads addresses after success', async () => {
    getAddresses.mockResolvedValue(addresses)
    deleteAddress.mockResolvedValue({})

    const wrapper = mountView()
    await flushPromises()
    getAddresses.mockClear()

    await buttonByText(wrapper, '删除').trigger('click')
    await flushPromises()

    expect(deleteAddress).toHaveBeenCalledWith(900002)
    expect(getAddresses).toHaveBeenCalledTimes(1)
  })

  it('validates required fields before creating an address', async () => {
    getAddresses.mockResolvedValue(addresses)

    const wrapper = mountView()
    await flushPromises()
    await buttonByText(wrapper, '保存地址').trigger('click')
    await flushPromises()

    expect(createAddress).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('请填写收货人')
    expect(wrapper.text()).toContain('请填写手机号')
    expect(wrapper.text()).toContain('请填写详细地址')
  })
})
