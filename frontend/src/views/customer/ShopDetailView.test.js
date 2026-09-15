import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import ShopDetailView from './ShopDetailView.vue'
import { addCartItem } from '../../api/cart'
import { getCategories, getProducts } from '../../api/customerShop'
import { getSetmeals } from '../../api/setmeal'

vi.mock('../../api/customerShop', () => ({
  getCategories: vi.fn(),
  getProducts: vi.fn(),
}))

vi.mock('../../api/cart', () => ({
  addCartItem: vi.fn(),
}))

vi.mock('../../api/setmeal', () => ({
  getSetmeals: vi.fn(),
}))

const setmealPage = {
  records: [
    {
      id: 700001,
      shopId: 900001,
      categoryId: 900002,
      name: '双人套餐',
      price: 39.9,
      description: '两荤一素配例汤',
      status: 1,
      dishes: [
        { dishId: 900001, dishName: '招牌牛肉饭', dishPrice: 18, copies: 2 },
        { dishId: 900002, dishName: '例汤', dishPrice: 5, copies: 1 },
      ],
    },
  ],
  total: 1,
}

vi.mock('vue-router', () => ({
  useRoute: () => ({
    params: {
      shopId: '900001',
    },
  }),
}))

const categories = [
  {
    id: 900001,
    type: 1,
    name: '热销推荐',
    sort: 1,
    createdAt: '2026-09-14T12:00:00',
    updatedAt: '2026-09-14T12:00:00',
  },
]

const productPage = {
  records: [
    {
      id: 900001,
      categoryId: 900001,
      name: '招牌牛肉饭',
      price: 18.0,
      stock: 100,
      image: null,
      description: '米饭搭配牛肉和时蔬',
      status: 1,
      flavors: [],
    },
  ],
  total: 1,
  page: 1,
  pageSize: 50,
}

function mountView() {
  return mount(ShopDetailView, {
    global: {
      stubs: {
        ElButton: { template: '<button :disabled="disabled" @click="$emit(\'click\')"><slot /></button>', props: ['disabled'] },
        ElCard: { template: '<section><slot /></section>' },
        ElMessage: true,
      },
    },
  })
}

describe('ShopDetailView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getSetmeals.mockResolvedValue({ records: [], total: 0 })
  })

  it('loads dish categories on mount', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)

    mountView()
    await flushPromises()

    expect(getCategories).toHaveBeenCalledWith(900001, 1)
  })

  it('loads products on mount', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)

    mountView()
    await flushPromises()

    expect(getProducts).toHaveBeenCalledWith(900001, {
      page: 1,
      pageSize: 50,
    })
  })

  it('shows category names', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('热销推荐')
  })

  it('shows product name, price and stock', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('招牌牛肉饭')
    expect(wrapper.text()).toContain('18')
    expect(wrapper.text()).toContain('100')
  })

  it('reloads products with categoryId when a category is clicked', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)

    const wrapper = mountView()
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text().includes('热销推荐')).trigger('click')

    expect(getProducts).toHaveBeenLastCalledWith(900001, {
      categoryId: 900001,
      page: 1,
      pageSize: 50,
    })
  })

  it('adds an available product to cart', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)
    addCartItem.mockResolvedValue({})

    const wrapper = mountView()
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text().includes('加入购物车')).trigger('click')

    expect(addCartItem).toHaveBeenCalledWith({
      itemType: 1,
      productId: 900001,
      setmealId: null,
      quantity: 1,
      dishFlavor: null,
    })
  })

  it('does not allow adding products without stock or not on sale', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue({
      ...productPage,
      records: [
        { ...productPage.records[0], stock: 0 },
        { ...productPage.records[0], id: 900002, name: '下架菜品', status: 0 },
      ],
    })

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('已售罄')
    expect(wrapper.text()).toContain('已下架')
    expect(wrapper.findAll('button').some((button) => button.text().includes('加入购物车') && !button.attributes('disabled'))).toBe(false)
  })

  it('shows add cart success and failure messages', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)
    addCartItem.mockRejectedValueOnce(new Error('加购失败')).mockResolvedValueOnce({})

    const wrapper = mountView()
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text().includes('加入购物车')).trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('加购失败')

    await wrapper.findAll('button').find((button) => button.text().includes('加入购物车')).trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('加入购物车成功')
  })

  it('loads setmeals on mount', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)

    mountView()
    await flushPromises()

    expect(getSetmeals).toHaveBeenCalledWith(900001, expect.objectContaining({ page: 1 }))
  })

  it('shows setmeal name, price and dishes', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)
    getSetmeals.mockResolvedValue(setmealPage)

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('本店套餐')
    expect(wrapper.text()).toContain('双人套餐')
    expect(wrapper.text()).toContain('39.90')
    expect(wrapper.text()).toContain('招牌牛肉饭 ×2')
    expect(wrapper.text()).toContain('例汤 ×1')
  })

  it('hides setmeal section when the shop has none', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).not.toContain('本店套餐')
  })

  it('adds a setmeal to cart with setmealId', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)
    getSetmeals.mockResolvedValue(setmealPage)
    addCartItem.mockResolvedValue({})

    const wrapper = mountView()
    await flushPromises()
    const button = wrapper.findAll('button').find((item) => item.text().includes('套餐加入购物车'))
    expect(button).toBeTruthy()
    if (!button) return
    await button.trigger('click')
    await flushPromises()

    expect(addCartItem).toHaveBeenCalledWith({
      itemType: 2,
      productId: null,
      setmealId: 700001,
      quantity: 1,
      dishFlavor: null,
    })
  })

  it('keeps products visible when setmeals fail to load', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)
    getSetmeals.mockRejectedValue(new Error('套餐加载失败'))

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('招牌牛肉饭')
  })
})
