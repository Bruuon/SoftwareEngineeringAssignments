import { afterEach, expect, it, vi } from 'vitest'
import { getCurrentMapPosition } from './amap'

afterEach(() => vi.unstubAllGlobals())

it('converts the browser GPS coordinates to AMap coordinates', async () => {
  vi.stubGlobal('isSecureContext', true)
  vi.stubGlobal('navigator', {
    geolocation: {
      getCurrentPosition: (success) => success({ coords: { longitude: 117.308, latitude: 38.997 } }),
    },
  })
  const converted = { getLng: () => 117.314, getLat: () => 38.998 }
  const convertFrom = vi.fn((_point, _system, done) => done('complete', { locations: [converted] }))

  await expect(getCurrentMapPosition({ convertFrom })).resolves.toBe(converted)
  expect(convertFrom).toHaveBeenCalledWith([117.308, 38.997], 'gps', expect.any(Function))
})

it('explains how to allow location access when permission is denied', async () => {
  vi.stubGlobal('isSecureContext', true)
  vi.stubGlobal('navigator', {
    geolocation: { getCurrentPosition: (_success, failed) => failed({ code: 1 }) },
  })
  const convertFrom = vi.fn()

  await expect(getCurrentMapPosition({ convertFrom })).rejects.toThrow('请在浏览器中允许此网站获取位置')
  expect(convertFrom).not.toHaveBeenCalled()
})
