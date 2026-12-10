import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import ShopDetailView from './ShopDetailView.vue'
import { addCartItem, getCartItems } from '../../api/cart'
import { getCategories, getProducts, getShopDetail } from '../../api/customerShop'
import { getSetmeals } from '../../api/setmeal'
import { claimCoupon, getClaimableTemplates } from '../../api/coupon'

vi.mock('../../api/customerShop', () => ({
  getCategories: vi.fn(),
  getProducts: vi.fn(),
  getShopDetail: vi.fn(),
}))

vi.mock('../../api/cart', () => ({
  addCartItem: vi.fn(),
  getCartItems: vi.fn(),
}))

vi.mock('../../api/setmeal', () => ({
  getSetmeals: vi.fn(),
}))

vi.mock('../../api/coupon', () => ({
  claimCoupon: vi.fn(),
  getClaimableTemplates: vi.fn(),
}))

// 模板实体金额是分
const claimableTemplates = [
  { id: 900001, name: '平台满 30 减 12', type: 2, faceValue: 1200, threshold: 3000, shopId: null, remainingStock: 998 },
  { id: 900004, name: '川香小馆专属满 50 减 8', type: 2, faceValue: 800, threshold: 5000, shopId: 900001, remainingStock: 200 },
]

const claimableTemplateCopies = () => claimableTemplates.map((template) => ({ ...template }))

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
    getShopDetail.mockResolvedValue({ shopName: '演示轻食店', businessStatus: 1 })
    getSetmeals.mockResolvedValue({ records: [], total: 0 })
    getClaimableTemplates.mockResolvedValue([])
    getCartItems.mockResolvedValue([])
  })

  it.each([
    [0, '店铺休息中'],
    [2, '店铺临时闭店'],
  ])('keeps the menu readable and disables ordering for shop status %s', async (status, label) => {
    getShopDetail.mockResolvedValue({ shopName: '演示早餐铺', businessStatus: status })
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)
    getSetmeals.mockResolvedValue(setmealPage)

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain(label)
    for (const name of ['招牌牛肉饭', '双人套餐']) {
      const button = wrapper.get(`button[aria-label="${label} · ${name}"]`)
      expect(button.element.disabled).toBe(true)
      await button.trigger('click')
    }
    expect(addCartItem).not.toHaveBeenCalled()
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

  it('loads claimable coupons of the shop on mount', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)

    mountView()
    await flushPromises()

    expect(getClaimableTemplates).toHaveBeenCalledWith(900001)
  })

  it('shows claimable coupons with amounts in yuan', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)
    getClaimableTemplates.mockResolvedValue(claimableTemplateCopies())

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('本店可领红包')
    expect(wrapper.text()).toContain('平台满 30 减 12')
    expect(wrapper.text()).toContain('川香小馆专属满 50 减 8')
    expect(wrapper.text()).toContain('12.00')
    expect(wrapper.text()).not.toContain('1200.00')
  })

  it('hides coupon section when nothing to claim', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)

    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).not.toContain('本店可领红包')
  })

  it('claims a coupon from the shop page', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)
    getClaimableTemplates.mockResolvedValue(claimableTemplateCopies())
    claimCoupon.mockResolvedValue({ code: 'CPN9' })

    const wrapper = mountView()
    await flushPromises()
    const claim = wrapper.findAll('button').find((item) => item.text().includes('领取'))
    expect(claim).toBeTruthy()
    if (!claim) return
    await claim.trigger('click')
    await flushPromises()

    expect(claimCoupon).toHaveBeenCalledWith(900001, expect.any(String))
    expect(wrapper.text()).toContain('领取成功')
  })

  it('shows claim failure reason', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)
    getClaimableTemplates.mockResolvedValue(claimableTemplateCopies())
    claimCoupon.mockRejectedValue(new Error('已达领取上限'))

    const wrapper = mountView()
    await flushPromises()
    const claim = wrapper.findAll('button').find((item) => item.text().includes('领取'))
    expect(claim).toBeTruthy()
    if (!claim) return
    await claim.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('已达领取上限')
  })
})
