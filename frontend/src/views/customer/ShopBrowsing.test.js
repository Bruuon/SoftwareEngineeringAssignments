import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { getCategories, getProducts, getShopDetail, getShops } from '../../api/customerShop'
import { getCartItems } from '../../api/cart'
import { getClaimableTemplates } from '../../api/coupon'
import { getSetmeals } from '../../api/setmeal'
import ShopDetailView from './ShopDetailView.vue'
import ShopListView from './ShopListView.vue'

vi.mock('../../api/customerShop', () => ({
  getCategories: vi.fn(),
  getProducts: vi.fn(),
  getShopDetail: vi.fn(),
  getShops: vi.fn(),
}))
vi.mock('../../api/cart', () => ({ getCartItems: vi.fn(), addCartItem: vi.fn() }))
vi.mock('../../api/coupon', () => ({ getClaimableTemplates: vi.fn(), claimCoupon: vi.fn() }))
vi.mock('../../api/setmeal', () => ({ getSetmeals: vi.fn() }))
vi.mock('vue-router', () => ({ useRoute: () => ({ params: { shopId: '1' } }) }))

function mountList() {
  return mount(ShopListView, {
    global: {
      stubs: { ElEmpty: { template: '<div>暂无店铺</div>' } },
    },
  })
}

function button(view, text) {
  return view.findAll('button').find((item) => item.text() === text)
}

function shop(id, businessStatus) {
  return {
    id,
    shopName: `店铺 ${id}`,
    businessStatus,
    deliveryFee: 0,
    minOrderAmount: 15,
  }
}

const openShops = Array.from({ length: 10 }, (_, index) => shop(index + 1, 1))

describe('店铺浏览和筛选', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('默认包含营业和休息店铺，营业筛选可以取消，翻页只取还有数据的状态', async () => {
    getShops.mockImplementation(async ({ status, page }) => {
      if (status === 1) {
        return { records: page === 1 ? openShops : [shop(11, 1)], total: 11 }
      }
      if (status === 0) {
        return { records: [shop(20, 0)], total: 1 }
      }
      return { records: [shop(30, 2)], total: 1 }
    })
    const view = mountList()
    await flushPromises()
    expect(view.findAll('article')).toHaveLength(12)
    expect(view.find('article').text()).toContain('店铺 1')
    expect(view.text()).toContain('临时闭店')

    await button(view, '营业中').trigger('click')
    expect(view.findAll('article')).toHaveLength(10)
    expect(view.text()).not.toContain('店铺 20')
    await button(view, '营业中').trigger('click')
    expect(view.text()).toContain('店铺 20')

    getShops.mockClear()
    await button(view, '加载更多店铺').trigger('click')
    await flushPromises()
    expect(getShops).toHaveBeenCalledTimes(1)
    expect(getShops).toHaveBeenCalledWith({ status: 1, page: 2, pageSize: 10 })
    expect(view.findAll('article')).toHaveLength(13)
    expect(button(view, '加载更多店铺')).toBeUndefined()
  })

  it('一个状态加载失败时保留已显示的店铺，重试只请求失败的页', async () => {
    getShops.mockImplementation(async ({ status }) => {
      if (status === 2) {
        throw new Error('临时闭店列表暂不可用')
      }
      return { records: [shop(status + 1, status)], total: 1 }
    })
    const view = mountList()
    await flushPromises()
    expect(view.findAll('article')).toHaveLength(2)
    expect(view.get('[role="alert"]').text()).toContain('临时闭店列表暂不可用')

    getShops.mockClear()
    getShops.mockResolvedValue({ records: [shop(3, 2)], total: 1 })
    await button(view, '重试').trigger('click')
    await flushPromises()
    expect(getShops).toHaveBeenCalledTimes(1)
    expect(getShops).toHaveBeenCalledWith({ status: 2, page: 1, pageSize: 10 })
    expect(view.findAll('article')).toHaveLength(3)
    expect(view.find('[role="alert"]').exists()).toBe(false)
  })

  it('支持按关键词搜索店铺，并可清空搜索恢复列表', async () => {
    getShops.mockImplementation(async ({ status, keyword }) => {
      if (keyword === '面馆') {
        return status === 1
          ? { records: [{ ...shop(88, 1), shopName: '川味面馆' }], total: 1 }
          : { records: [], total: 0 }
      }
      return status === 1
        ? { records: [shop(1, 1)], total: 1 }
        : { records: [], total: 0 }
    })

    const view = mountList()
    await flushPromises()
    expect(view.text()).toContain('店铺 1')

    getShops.mockClear()
    await view.get('input[type="search"]').setValue('  面馆  ')
    await view.get('form[role="search"]').trigger('submit')
    await flushPromises()

    expect(getShops).toHaveBeenCalledWith({ status: 1, page: 1, pageSize: 10, keyword: '面馆' })
    expect(view.text()).toContain('川味面馆')
    expect(view.text()).not.toContain('店铺 1')

    getShops.mockClear()
    await view.get('button[aria-label="清空搜索"]').trigger('click')
    await flushPromises()

    expect(getShops).toHaveBeenCalledWith({ status: 1, page: 1, pageSize: 10 })
    expect(view.text()).toContain('店铺 1')
  })

  it('搜索无结果时显示提示并可一键清空搜索', async () => {
    getShops.mockImplementation(async ({ status, keyword }) => {
      if (keyword) {
        return { records: [], total: 0 }
      }
      return status === 1 ? { records: [shop(1, 1)], total: 1 } : { records: [], total: 0 }
    })

    const view = mountList()
    await flushPromises()

    await view.get('input[type="search"]').setValue('不存在的店')
    await view.get('form[role="search"]').trigger('submit')
    await flushPromises()

    expect(view.text()).toContain('没有找到与「不存在的店」相关的店铺')
    await button(view, '清空搜索').trigger('click')
    await flushPromises()

    expect(view.text()).toContain('店铺 1')
  })

  it.each(['成功', '失败'])('上一个分类的请求稍后%s时，仍显示当前分类', async (result) => {
    getShopDetail.mockResolvedValue({ shopName: '面馆' })
    getCategories.mockResolvedValue([
      { id: 7, name: '小食' },
      { id: 8, name: '主菜' },
    ])
    getSetmeals.mockResolvedValue({ records: [] })
    getClaimableTemplates.mockResolvedValue([])
    getCartItems.mockResolvedValue([])
    const dish = { id: 1, name: '红烧牛肉', price: 10, status: 1, stock: 5 }
    let finishPrevious
    getProducts.mockImplementation(async (_id, params) => {
      if (params.categoryId === 7) {
        return new Promise((resolve, reject) => {
          finishPrevious = () => {
            if (result === '成功') {
              resolve({ records: [{ ...dish, name: '旧分类菜品' }] })
            } else {
              reject(new Error('旧分类请求失败'))
            }
          }
        })
      }
      return { records: params.categoryId === 8 ? [dish] : [] }
    })

    const view = mount(ShopDetailView)
    await flushPromises()
    await button(view, '小食').trigger('click')
    expect(view.text()).toContain('正在加载商品')
    await button(view, '主菜').trigger('click')
    await flushPromises()
    finishPrevious()
    await flushPromises()
    expect(view.text()).toContain('红烧牛肉')
    expect(view.text()).not.toContain('旧分类')
  })
})
