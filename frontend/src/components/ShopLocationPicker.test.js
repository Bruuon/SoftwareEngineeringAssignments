import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { loadAMap, lookupMapAddress, searchMapPlaces } from '@/utils/amap'
import ShopLocationPicker from './ShopLocationPicker.vue'

vi.mock('@/utils/amap', async (importOriginal) => ({
  ...(await importOriginal()),
  loadAMap: vi.fn(),
  lookupMapAddress: vi.fn(),
  searchMapPlaces: vi.fn(),
}))

const lngLat = (longitude, latitude) => ({ getLng: () => longitude, getLat: () => latitude })

function mountPicker(props) {
  return mount(ShopLocationPicker, {
    props,
    global: {
      stubs: {
        ElInput: {
          props: ['modelValue'],
          emits: ['update:modelValue'],
          template: `<input :value="modelValue" @input="$emit('update:modelValue', $event.target.value)" />`,
        },
        ElButton: { template: '<button type="button"><slot /></button>' },
      },
    },
  })
}

describe('ShopLocationPicker', () => {
  const map = { on: vi.fn(), off: vi.fn(), add: vi.fn(), setZoomAndCenter: vi.fn(), destroy: vi.fn() }
  const marker = { on: vi.fn(), off: vi.fn(), getPosition: vi.fn(), setPosition: vi.fn(), setDraggable: vi.fn() }
  const createMarker = vi.fn(function () { return marker })

  beforeEach(() => {
    vi.clearAllMocks()
    map.on.mockImplementation((event, callback) => {
      if (event === 'complete') callback()
    })
    loadAMap.mockResolvedValue({ Map: function () { return map }, Marker: createMarker })
    lookupMapAddress.mockResolvedValue('')
  })

  it('uses map clicks and the final dragged marker position, starting unselected', async () => {
    const wrapper = mountPicker()
    await flushPromises()
    expect(createMarker).not.toHaveBeenCalled()
    expect(wrapper.emitted('select')).toBeUndefined()

    map.on.mock.calls.find(([event]) => event === 'click')[1]({ lnglat: lngLat(113.327, 23.129) })
    marker.getPosition.mockReturnValue(lngLat(113.328, 23.130))
    marker.on.mock.calls.find(([event]) => event === 'dragend')[1]()
    await flushPromises()

    expect(wrapper.emitted('select')).toEqual([
      [{ longitude: 113.327, latitude: 23.129 }],
      [{ longitude: 113.328, latitude: 23.13 }],
    ])
    wrapper.unmount()
    expect(map.off).toHaveBeenCalledWith('click', expect.any(Function))
    expect(marker.off).toHaveBeenCalledWith('dragend', expect.any(Function))
    expect(map.destroy).toHaveBeenCalledTimes(1)
  })

  it('restores the saved point and applies the coordinates and address of a search result', async () => {
    searchMapPlaces.mockResolvedValue([{
      id: 'place-1', name: '示例小馆', address: '示例位置', longitude: 113.331, latitude: 23.135,
    }])
    const wrapper = mountPicker({ longitude: 113.327, latitude: 23.129 })
    await flushPromises()
    expect(createMarker).toHaveBeenCalledWith(expect.objectContaining({ position: [113.327, 23.129] }))

    await wrapper.get('input').setValue('示例小馆')
    await wrapper.get('.place-search button').trigger('click')
    await flushPromises()
    await wrapper.get('.places button').trigger('click')

    expect(searchMapPlaces).toHaveBeenCalledWith(expect.anything(), '示例小馆')
    expect(wrapper.emitted('select')).toEqual([
      [{ address: '示例位置', longitude: 113.331, latitude: 23.135 }],
    ])
    wrapper.unmount()
  })
})
