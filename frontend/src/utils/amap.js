import AMapLoader from '@amap/amap-jsapi-loader'

export const BEIYANGYUAN_CENTER = [117.314542, 38.997899]

const servicePath = '/_AMapService'
let loadingSdk

async function webKey() {
  try {
    const response = await fetch('/amap-config.json', { signal: AbortSignal.timeout(8000) })
    if (response.ok) return (await response.json()).key?.trim()
  } catch {
    throw new Error('地图配置加载失败，请重试')
  }
  throw new Error('地图配置加载失败，请重试')
}

export function loadAMap() {
  if (!loadingSdk) {
    loadingSdk = (async () => {
      const key = await webKey()
      if (!key) throw new Error('未配置高德地图，请联系管理员')
      window._AMapSecurityConfig = { serviceHost: window.location.origin + servicePath }
      try {
        return await AMapLoader.load({ key, version: '2.0' })
      } catch {
        AMapLoader.reset()
        throw new Error('高德地图加载失败，请检查网络或地图配置后重试')
      }
    })().catch((error) => {
      loadingSdk = undefined
      throw error
    })
  }
  return loadingSdk
}

export function mapLifecycle(map) {
  let settled = false
  const ready = new Promise((resolve, reject) => {
    const onComplete = () => finish()
    const timeout = setTimeout(() => finish(new Error('地图底图加载超时，请重试')), 15000)

    function finish(error) {
      settled = true
      clearTimeout(timeout)
      map.off('complete', onComplete)
      if (error) reject(error)
      else resolve()
    }

    map.on('complete', onComplete)
  })

  return {
    ready,
    destroy() {
      const dispose = () => map.destroy()
      // SDK 加载底图时仍会访问地图实例，等待初始化完成后再释放。
      if (settled) dispose()
      else ready.then(dispose, dispose)
    },
  }
}

function queryAMap(AMap, plugin, query) {
  return new Promise((resolve, reject) => {
    const timeout = setTimeout(() => reject(new Error('高德地址服务超时，请重试')), 8000)
    const fail = (error) => {
      clearTimeout(timeout)
      reject(error)
    }
    const onPluginLoaded = () => {
      try {
        query((status, result) => {
          clearTimeout(timeout)
          if (status === 'complete') resolve(result)
          else if (status === 'no_data') resolve(null)
          else reject(new Error('高德地址服务暂时不可用'))
        })
      } catch (error) {
        fail(error)
      }
    }
    try {
      AMap.plugin(plugin, onPluginLoaded)
    } catch (error) {
      fail(error)
    }
  })
}

export function mapCoordinates(lngLat) {
  return {
    longitude: Number(lngLat.getLng().toFixed(6)),
    latitude: Number(lngLat.getLat().toFixed(6)),
  }
}

export async function getCurrentMapPosition(AMap) {
  if (!window.isSecureContext) {
    throw new Error('请通过 HTTPS 或 localhost 打开页面后定位')
  }
  if (!navigator.geolocation) {
    throw new Error('当前浏览器不支持定位')
  }

  const { longitude, latitude } = await new Promise((resolve, reject) => {
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => resolve(coords),
      ({ code }) => {
        const message = {
          1: '请在浏览器中允许此网站获取位置后重试',
          2: '暂时无法获取当前位置，请检查设备定位设置',
          3: '定位超时，请重试',
        }[code]
        reject(new Error(message || '定位失败，请重试'))
      },
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 0 },
    )
  })

  // 浏览器返回 GPS 坐标，高德地图使用 GCJ-02 坐标。
  return new Promise((resolve, reject) => {
    const conversionError = () => new Error('地图坐标转换失败，请重试')
    const timeout = setTimeout(() => reject(conversionError()), 8000)
    try {
      AMap.convertFrom([longitude, latitude], 'gps', (status, result) => {
        clearTimeout(timeout)
        if (status === 'complete' && result?.locations?.[0]) resolve(result.locations[0])
        else reject(conversionError())
      })
    } catch {
      clearTimeout(timeout)
      reject(conversionError())
    }
  })
}

export async function searchMapPlaces(AMap, keyword) {
  const result = await queryAMap(AMap, 'AMap.PlaceSearch', (callback) => {
    new AMap.PlaceSearch({ pageSize: 8 }).search(keyword, callback)
  })
  return (result?.poiList?.pois ?? []).filter((place) => place.location).map((place) => ({
    id: place.id,
    name: place.name,
    address: [...new Set([place.pname, place.cityname, place.adname, place.address].flat().filter(Boolean))]
      .join('') || place.name,
    ...mapCoordinates(place.location),
  }))
}

export async function lookupMapAddress(AMap, { longitude, latitude }) {
  const result = await queryAMap(AMap, 'AMap.Geocoder', (callback) => {
    new AMap.Geocoder().getAddress([longitude, latitude], callback)
  })
  return result?.regeocode?.formattedAddress || ''
}
