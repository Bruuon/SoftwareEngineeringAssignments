import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { getShopMapPoints } from '@/api/customerShop'
import { BEIYANGYUAN_CENTER, getCurrentMapPosition, loadAMap } from '@/utils/amap'
import FoodMapView from './FoodMapView.vue'

vi.mock('@/api/customerShop', () => ({ getShopMapPoints: vi.fn() }))
vi.mock('@/utils/amap', async (importOriginal) => ({
  ...(await importOriginal()),
  getCurrentMapPosition: vi.fn(),
  loadAMap: vi.fn(),
}))

const points = [
  { id: 12, shopName: '示例早餐铺', address: '示例位置', businessStatus: 1, longitude: 113.315, latitude: 23.099 },
  { id: 18, shopName: '示例轻食店', address: '示例位置', businessStatus: 1, longitude: 113.327, latitude: 23.129 },
]

describe('FoodMapView', () => {
  const pins = new Map()
  const map = { on: vi.fn(), off: vi.fn(), add: vi.fn(), setFitView: vi.fn(), setCenter: vi.fn(), destroy: vi.fn() }
  const createMap = vi.fn()
  const createMarker = vi.fn()
  const mountView = () => mount(FoodMapView, { global: { stubs: { RouterLink: RouterLinkStub } } })

  beforeEach(() => {
    vi.resetAllMocks()
    pins.clear()
    map.on.mockImplementation((event, callback) => {
      if (event === 'complete') callback()
    })
    createMap.mockImplementation(function () { return map })
    createMarker.mockImplementation(function ({ content }) {
      pins.set(content.title, content)
    })
    loadAMap.mockResolvedValue({ Map: createMap, Marker: createMarker })
    getShopMapPoints.mockResolvedValue(points)
  })

  it('renders coordinates, shows the clicked shop, and links to its existing details', async () => {
    const wrapper = mountView()
    await flushPromises()

    expect(createMarker).toHaveBeenCalledWith(expect.objectContaining({ position: [113.315, 23.099] }))
    expect(createMarker).toHaveBeenCalledTimes(2)
    pins.get('示例早餐铺').click()
    await wrapper.vm.$nextTick()

    expect(wrapper.get('.selected-shop').text()).toContain('示例位置')
    expect(wrapper.text()).not.toContain('营业中')
    expect(wrapper.getComponent(RouterLinkStub).props('to')).toBe('/customer/shops/12')
    expect(map.setCenter).not.toHaveBeenCalled()
    expect(wrapper.text()).not.toContain('地图上的店铺')
    wrapper.unmount()
    expect(map.destroy).toHaveBeenCalledTimes(1)
  })

  it('renders an empty map centered on Beiyangyuan with locating still available', async () => {
    getShopMapPoints.mockResolvedValue([])
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('暂无已标注位置的营业店铺')
    expect(createMap).toHaveBeenCalledWith(expect.anything(), { center: BEIYANGYUAN_CENTER, zoom: 15 })
    expect(wrapper.get('.locate-button').element.disabled).toBe(false)
    wrapper.unmount()
  })

  it('asks for location on click and centers the map on the result', async () => {
    getCurrentMapPosition.mockResolvedValue([117.31, 39.01])
    const wrapper = mountView()
    await flushPromises()

    expect(getCurrentMapPosition).not.toHaveBeenCalled()
    await wrapper.get('.locate-button').trigger('click')
    await flushPromises()
    expect(getCurrentMapPosition).toHaveBeenCalledOnce()
    expect(map.setCenter).toHaveBeenCalledWith([117.31, 39.01], true)
    wrapper.unmount()
  })

  it('shows a location failure without moving the map and allows a retry', async () => {
    getCurrentMapPosition.mockRejectedValue(new Error('请允许定位'))
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('.locate-button').trigger('click')
    await flushPromises()
    expect(wrapper.get('.location-error').text()).toBe('请允许定位')
    expect(map.setCenter).not.toHaveBeenCalled()
    expect(wrapper.get('.locate-button').element.disabled).toBe(false)
    wrapper.unmount()
  })

  it('lets the SDK finish loading before destroying a map the customer left early', async () => {
    map.on.mockImplementation(() => {})
    const wrapper = mountView()
    await flushPromises()
    expect(createMarker).not.toHaveBeenCalled()

    wrapper.unmount()
    expect(map.destroy).not.toHaveBeenCalled()
    map.on.mock.calls.find(([event]) => event === 'complete')[1]()
    await flushPromises()
    expect(map.destroy).toHaveBeenCalledTimes(1)
    expect(createMarker).not.toHaveBeenCalled()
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
