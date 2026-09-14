import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import ShopListView from './ShopListView.vue'
import { getShops } from '../../api/customerShop'

vi.mock('../../api/customerShop', () => ({
  getShops: vi.fn(),
}))

const shopPage = {
  records: [
    {
      id: 900001,
      shopName: '演示轻食店',
      address: '演示市演示区幸福路100号',
      phone: '13900000002',
      description: '用于交付演示的营业店铺',
      logo: null,
      businessStatus: 1,
    },
  ],
  total: 1,
  page: 1,
  pageSize: 10,
}

function mountView() {
  return mount(ShopListView, {
    global: {
      stubs: {
        ElButton: { template: '<button @click="$emit(\'click\')"><slot /></button>' },
        ElCard: { template: '<section><slot /></section>' },
        ElEmpty: { template: '<div><slot />暂无店铺</div>' },
      },
      mocks: {
        $router: {
          back: vi.fn(),
          push: vi.fn(),
        },
      },
    },
  })
}

describe('ShopListView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('loads open shops on mount', async () => {
    getShops.mockResolvedValue(shopPage)

    mountView()
    await flushPromises()

    expect(getShops).toHaveBeenCalledWith({
      status: 1,
      page: 1,
      pageSize: 10,
    })
  })

  it('shows shop information and enter action', async () => {
    getShops.mockResolvedValue(shopPage)

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('演示轻食店')
    expect(wrapper.text()).toContain('用于交付演示的营业店铺')
    expect(wrapper.text()).toContain('进入店铺')
  })

  it('navigates to shop detail when entering a shop', async () => {
    getShops.mockResolvedValue(shopPage)
    const push = vi.fn()

    const wrapper = mount(ShopListView, {
      global: {
        stubs: {
          ElButton: { template: '<button @click="$emit(\'click\')"><slot /></button>' },
          ElCard: { template: '<section @click="$emit(\'click\')"><slot /></section>' },
        },
        mocks: {
          $router: { back: vi.fn(), push },
        },
      },
    })
    await flushPromises()

    const enterButton = wrapper.findAll('button').find((button) => button.text().includes('进入店铺'))
    expect(enterButton).toBeTruthy()
    if (!enterButton) return
    await enterButton.trigger('click')

    expect(push).toHaveBeenCalledWith('/customer/shops/900001')
  })

  it('shows an empty message when there are no shops', async () => {
    getShops.mockResolvedValue({
      records: [],
      total: 0,
      page: 1,
      pageSize: 10,
    })

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('暂无店铺')
  })

  it('shows an error message and stops loading when loading shops fails', async () => {
    getShops.mockRejectedValue(new Error('店铺加载失败'))

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('店铺加载失败')
    expect(wrapper.text()).not.toContain('加载中')
  })
})
