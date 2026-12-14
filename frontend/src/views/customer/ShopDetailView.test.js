import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import ShopDetailView from './ShopDetailView.vue'
import { addCartItem, getCartItems, updateCartItem } from '../../api/cart'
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
  updateCartItem: vi.fn(),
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

const cartBadges = (wrapper) =>
  wrapper.get('.cart-fab').findAll('.cart-badge').map((badge) => badge.text())

const otherShopCart = {
  shopId: 900002,
  items: [{ quantity: 4 }],
  totalAmount: 80,
  minOrderAmount: 10,
}

describe('ShopDetailView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getShopDetail.mockResolvedValue({ shopName: '演示轻食店', businessStatus: 1 })
    getSetmeals.mockResolvedValue({ records: [], total: 0 })
    getClaimableTemplates.mockResolvedValue([])
    getCartItems.mockReset().mockResolvedValue([])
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

  it('hides all badges when only another shop has items', async () => {
    getCartItems.mockResolvedValue([otherShopCart])
    const wrapper = mountView()
    await flushPromises()

    expect(cartBadges(wrapper)).toEqual([])
  })

  it.each([
    ['5.00', ['3', '￥5', '未达起送价']],
    ['19.99', ['3', '￥19.99', '未达起送价']],
    ['20.00', ['3', '￥20']],
    ['25.50', ['3', '￥25.50']],
  ])('shows this shop’s badges at ￥%s excluding delivery', async (totalAmount, badges) => {
    getCartItems.mockResolvedValue([
      otherShopCart,
      {
        shopId: '900001',
        items: [{ quantity: 1 }, { quantity: 2 }],
        totalAmount,
        deliveryFee: 3,
        minOrderAmount: '20.00',
      },
    ])
    const wrapper = mountView()
    await flushPromises()

    expect(cartBadges(wrapper)).toEqual(badges)
  })

  it('updates the badges after adding a dish and then a setmeal', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue(productPage)
    getSetmeals.mockResolvedValue(setmealPage)
    addCartItem.mockResolvedValue({})
    const group = { shopId: 900001, minOrderAmount: 20, items: [{ quantity: 1 }], totalAmount: 18 }
    getCartItems
      .mockResolvedValueOnce([])
      .mockResolvedValueOnce([group])
      .mockResolvedValueOnce([{ ...group, items: [...group.items, { quantity: 1 }], totalAmount: 57.9 }])
    const wrapper = mountView()
    await flushPromises()
    expect(cartBadges(wrapper)).toEqual([])

    await wrapper.get('button[aria-label="加入购物车 · 招牌牛肉饭"]').trigger('click')
    await flushPromises()
    expect(cartBadges(wrapper)).toEqual(['1', '￥18', '未达起送价'])

    await wrapper.get('button[aria-label="套餐加入购物车 · 双人套餐"]').trigger('click')
    await flushPromises()
    expect(cartBadges(wrapper)).toEqual(['2', '￥57.90'])
  })

  it('ignores a late cart response when two dishes are added quickly', async () => {
    getCategories.mockResolvedValue(categories)
    getProducts.mockResolvedValue({
      records: [productPage.records[0], { ...productPage.records[0], id: 900002, name: '例汤', price: 5 }],
    })
    addCartItem.mockResolvedValue({})
    const wrapper = mountView()
    await flushPromises()

    const first = Promise.withResolvers()
    const group = { shopId: 900001, minOrderAmount: 20, items: [{ quantity: 1 }], totalAmount: 18 }
    getCartItems.mockReturnValueOnce(first.promise).mockResolvedValueOnce([
      { ...group, items: [...group.items, { quantity: 1 }], totalAmount: 23 },
    ])
    await wrapper.get('button[aria-label="加入购物车 · 招牌牛肉饭"]').trigger('click')
    await flushPromises()
    await wrapper.get('button[aria-label="加入购物车 · 例汤"]').trigger('click')
    await flushPromises()
    expect(cartBadges(wrapper)).toEqual(['2', '￥23'])

    first.resolve([group])
    await flushPromises()
    expect(cartBadges(wrapper)).toEqual(['2', '￥23'])
  })

  describe('menu quantities', () => {
    const dish = { id: 41, productId: 900001, quantity: 1 }
    const group = (quantity) => ({
      shopId: 900001,
      items: [{ ...dish, quantity }],
      totalAmount: 18 * quantity,
      minOrderAmount: 20,
    })

    beforeEach(() => {
      getCategories.mockResolvedValue(categories)
      getProducts.mockResolvedValue(productPage)
      addCartItem.mockResolvedValue(dish)
      updateCartItem.mockResolvedValue(null)
    })

    it.each([
      ['招牌牛肉饭', { productId: 900001 }],
      ['双人套餐', { setmealId: 700001 }],
    ])('starts a separate flight for every successful increase of %s', async (name, item) => {
      getSetmeals.mockResolvedValue(setmealPage)
      const cart = (quantity) => [{ ...group(quantity), items: [{ ...item, id: 41, quantity }] }]
      getCartItems
        .mockResolvedValueOnce([])
        .mockResolvedValueOnce(cart(1))
        .mockResolvedValueOnce(cart(2))
        .mockResolvedValueOnce(cart(1))
      const wrapper = mountView()
      try {
        await flushPromises()
        vi.spyOn(wrapper.get('.cart-fab').element, 'getBoundingClientRect')
          .mockReturnValue(new DOMRect(200, 500, 100, 48))
        const card = wrapper.findAll('.product-card').find((node) => node.get('h3').text() === name)
        const click = async (selector) => {
          await card.get(selector).trigger('click')
          await flushPromises()
          return document.querySelectorAll('.cart-fly-item').length
        }
        expect(await click('.increase')).toBe(1)
        expect(await click('.increase')).toBe(2)
        expect(await click('.decrease')).toBe(2)
        addCartItem.mockRejectedValueOnce(new Error('库存不足'))
        expect(await click('.increase')).toBe(2)
      } finally {
        wrapper.unmount()
      }
    })

    it('expands the add button and keeps the dish, subtotal and delivery hint in sync down to zero', async () => {
      getCartItems
        .mockResolvedValueOnce([])
        .mockResolvedValueOnce([group(1)])
        .mockResolvedValueOnce([group(2)])
        .mockResolvedValueOnce([group(1)])
        .mockResolvedValueOnce([])
      const wrapper = mountView()
      await flushPromises()
      const card = wrapper.get('.product-card')
      const click = async (label) => {
        await card.get(`button[aria-label="${label} · 招牌牛肉饭"]`).trigger('click')
        await flushPromises()
      }

      expect(card.findAll('button')).toHaveLength(1)
      await click('加入购物车')
      expect(card.get('.quantity').text()).toBe('1')
      await click('增加数量')
      expect(card.get('.quantity').text()).toBe('2')
      expect(cartBadges(wrapper)).toEqual(['2', '￥36'])
      await click('减少数量')
      expect(updateCartItem).toHaveBeenLastCalledWith(41, 1)
      expect(card.get('.quantity').text()).toBe('1')
      expect(cartBadges(wrapper)).toEqual(['1', '￥18', '未达起送价'])
      await click('减少数量')
      expect(updateCartItem).toHaveBeenLastCalledWith(41, 0)
      expect(card.find('.quantity').exists()).toBe(false)
      expect(card.findAll('button')).toHaveLength(1)
      expect(cartBadges(wrapper)).toEqual([])
    })

    it('distinguishes a dish and a setmeal with the same ID and ignores other shops', async () => {
      getSetmeals.mockResolvedValue({ records: [{ ...setmealPage.records[0], id: dish.productId }] })
      getCartItems.mockResolvedValueOnce([
        { ...otherShopCart, items: [{ ...dish, id: 99, quantity: 8 }] },
        { ...group(1), items: [dish, { id: 42, setmealId: dish.productId, quantity: 2 }], totalAmount: 97.8 },
      ])
      const wrapper = mountView()
      await flushPromises()
      expect(wrapper.findAll('.quantity').map((node) => node.text())).toEqual(['1', '2'])
      await wrapper.get('button[aria-label="减少数量 · 双人套餐"]').trigger('click')
      await flushPromises()
      expect(updateCartItem).toHaveBeenCalledWith(42, 1)
    })

    it('allows removal at the stock limit and keeps the confirmed quantity if the change fails', async () => {
      getProducts.mockResolvedValue({ records: [{ ...productPage.records[0], stock: 1 }] })
      getCartItems.mockResolvedValue([group(1)])
      const change = Promise.withResolvers()
      updateCartItem.mockReturnValueOnce(change.promise)
      const wrapper = mountView()
      await flushPromises()
      const card = wrapper.get('.product-card')
      const minus = card.get('button[aria-label="减少数量 · 招牌牛肉饭"]')
      expect(card.get('button[aria-label="已达库存上限 · 招牌牛肉饭"]').element.disabled).toBe(true)
      await minus.trigger('click')
      expect(minus.element.disabled).toBe(true)
      change.reject(new Error('修改失败'))
      await flushPromises()
      expect(minus.element.disabled).toBe(false)
      expect(card.get('.quantity').text()).toBe('1')
      expect(cartBadges(wrapper)).toEqual(['1', '￥18', '未达起送价'])
      expect(wrapper.text()).toContain('修改失败')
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
