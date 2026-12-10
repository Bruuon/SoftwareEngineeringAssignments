import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { getShopMapPoints } from '@/api/customerShop'
import { loadAMap } from '@/utils/amap'
import FoodMapView from './FoodMapView.vue'

vi.mock('@/api/customerShop', () => ({ getShopMapPoints: vi.fn() }))
vi.mock('@/utils/amap', () => ({ loadAMap: vi.fn() }))

const points = [
  { id: 12, shopName: '示例早餐铺', address: '示例位置', businessStatus: 2, longitude: 113.315, latitude: 23.099 },
  { id: 18, shopName: '示例轻食店', address: '示例位置', businessStatus: 1, longitude: 113.327, latitude: 23.129 },
]

describe('FoodMapView', () => {
  const clickByShop = new Map()
  const map = { add: vi.fn(), setFitView: vi.fn(), panTo: vi.fn(), destroy: vi.fn() }
  const createMap = vi.fn()
  const createMarker = vi.fn()
  const mountView = () => mount(FoodMapView, { global: { stubs: { RouterLink: RouterLinkStub } } })

  beforeEach(() => {
    vi.resetAllMocks()
    clickByShop.clear()
    createMap.mockImplementation(function () { return map })
    createMarker.mockImplementation(function ({ title }) {
      return { on: (event, click) => { if (event === 'click') clickByShop.set(title, click) } }
    })
    loadAMap.mockResolvedValue({ Map: createMap, Marker: createMarker })
    getShopMapPoints.mockResolvedValue(points)
  })

  it('renders coordinates, shows the clicked shop, and links to its existing details', async () => {
    const wrapper = mountView()
    await flushPromises()

    expect(createMarker).toHaveBeenCalledWith(expect.objectContaining({ position: [113.315, 23.099] }))
    expect(createMarker).toHaveBeenCalledTimes(2)
    clickByShop.get('示例早餐铺')()
    await wrapper.vm.$nextTick()

    expect(wrapper.get('.selected-shop').text()).toContain('临时闭店')
    expect(wrapper.getComponent(RouterLinkStub).props('to')).toBe('/customer/shops/12')
    expect(map.panTo).toHaveBeenCalledWith([113.315, 23.099])
    wrapper.unmount()
    expect(map.destroy).toHaveBeenCalledTimes(1)
  })

  it('shows a usable empty state without loading the SDK', async () => {
    getShopMapPoints.mockResolvedValue([])
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('暂无已标注位置的店铺')
    expect(loadAMap).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('retries the SDK when the first load fails', async () => {
    loadAMap.mockRejectedValueOnce(new Error('高德地图加载失败'))
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toContain('高德地图加载失败')
    await wrapper.get('[role="alert"] button').trigger('click')
    await flushPromises()
    expect(createMarker).toHaveBeenCalledTimes(2)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    wrapper.unmount()
  })
})
