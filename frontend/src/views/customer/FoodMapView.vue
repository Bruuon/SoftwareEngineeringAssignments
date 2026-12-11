<template>
  <section class="food-map" aria-labelledby="food-map-title">
    <header class="map-heading">
      <h1 id="food-map-title">美食地图</h1>
    </header>
    <div class="map-frame">
      <div ref="mapElement" class="map-canvas" role="region" aria-label="店铺位置地图" />
      <div v-if="loading" class="map-message" role="status">正在加载美食地图</div>
      <div v-else-if="error" class="map-message" role="alert">
        <p>{{ error }}</p>
        <button type="button" class="map-button" @click="load">重试</button>
      </div>
      <template v-else>
        <div class="location-controls">
          <button type="button" class="map-button locate-button" :disabled="locating" @click="locateMe">
            <AppIcon name="locate" :size="19" />
            {{ locating ? '正在定位…' : '定位到我' }}
          </button>
          <p v-if="locationError" class="location-error" role="alert">{{ locationError }}</p>
        </div>
        <div v-if="!shops.length" class="map-empty" role="status">
          <span>暂无已标注位置的营业店铺</span>
          <RouterLink to="/customer/shops">浏览店铺</RouterLink>
        </div>
      </template>
    </div>
    <aside v-if="selectedShop" class="selected-shop" aria-live="polite">
      <div class="selected-shop-address">
        <h2>{{ selectedShop.shopName }}</h2>
        <p>{{ selectedShop.address }}</p>
      </div>
      <RouterLink class="map-button" :to="`/customer/shops/${selectedShop.id}`">
        查看店铺详情 <AppIcon name="arrow-right" :size="16" />
      </RouterLink>
    </aside>
  </section>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { getShopMapPoints } from '@/api/customerShop'
import AppIcon from '@/components/ui/AppIcon.vue'
import { BEIYANGYUAN_CENTER, getCurrentMapPosition, loadAMap, mapLifecycle } from '@/utils/amap'

const mapElement = ref(null)
const shops = ref([])
const selectedShop = ref(null)
const loading = ref(true)
const error = ref('')
const locating = ref(false)
const locationError = ref('')
let amap
let map
let lifecycle
let mounted = true

const position = (shop) => [Number(shop.longitude), Number(shop.latitude)]

async function locateMe() {
  if (!map || locating.value) return
  const activeMap = map
  locating.value = true
  locationError.value = ''
  try {
    const currentPosition = await getCurrentMapPosition(amap)
    if (map === activeMap) activeMap.setCenter(currentPosition, true)
  } catch (cause) {
    if (map === activeMap) locationError.value = cause.message || '定位失败，请重试'
  } finally {
    if (map === activeMap) locating.value = false
  }
}

function destroyMap() {
  lifecycle?.destroy()
  lifecycle = null
  map = null
}

async function load() {
  loading.value = true
  error.value = ''
  locating.value = false
  locationError.value = ''
  selectedShop.value = null
  destroyMap()
  try {
    const points = await getShopMapPoints()
    if (!mounted) return
    shops.value = points ?? []
    amap = await loadAMap()
    if (!mounted) return
    map = new amap.Map(mapElement.value, {
      center: shops.value.length ? position(shops.value[0]) : BEIYANGYUAN_CENTER,
      zoom: 15,
    })
    lifecycle = mapLifecycle(map)
    await lifecycle.ready
    if (!mounted) return
    const markers = shops.value.map((shop) => {
      const pin = document.createElement('button')
      pin.type = 'button'
      pin.className = 'food-map-pin'
      pin.title = shop.shopName
      pin.setAttribute('aria-label', `查看店铺位置 · ${shop.shopName}`)
      pin.addEventListener('click', (event) => {
        event.stopPropagation()
        selectedShop.value = shop
      })
      return new amap.Marker({
        position: position(shop),
        content: pin,
        anchor: 'bottom-center',
      })
    })
    if (markers.length) map.add(markers)
    if (markers.length > 1) map.setFitView(markers, true, [62, 62, 62, 62], 16)
  } catch (cause) {
    destroyMap()
    if (mounted) error.value = cause.message || '地图加载失败，请重试'
  } finally {
    if (mounted) loading.value = false
  }
}

onMounted(load)
onBeforeUnmount(() => {
  mounted = false
  destroyMap()
})
</script>

<style scoped>
.map-heading { margin-bottom: 20px; }
.map-heading h1 { margin: 0; font-size: clamp(2rem, 4vw, 3rem); }
.map-frame {
  position: relative;
  height: clamp(375px, 65vh, 650px);
  overflow: hidden;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-subtle);
}
.map-canvas, .map-message { position: absolute; inset: 0; }
.map-canvas { isolation: isolate; }
.map-canvas :deep(.food-map-pin) {
  position: relative;
  display: grid;
  width: 44px;
  height: 48px;
  place-items: center;
  padding: 0;
  border: 0;
  background: transparent;
  cursor: pointer;
}
.map-canvas :deep(.food-map-pin::before) {
  position: absolute;
  top: 4px;
  width: 32px;
  height: 32px;
  border: 3px solid var(--bg-surface);
  border-radius: 50% 50% 50% 0;
  background: var(--accent-terracotta);
  box-shadow: var(--shadow-card);
  content: '';
  transform: rotate(-45deg);
}
.map-canvas :deep(.food-map-pin::after) {
  position: absolute;
  top: 15px;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--bg-surface);
  content: '';
}
.map-canvas :deep(.food-map-pin:focus-visible) {
  border-radius: var(--radius-control);
  outline: 2px solid var(--bg-espresso);
}
.map-message {
  display: grid;
  align-content: center;
  justify-items: center;
  gap: 12px;
  padding: 16px;
  background: var(--bg-subtle);
  text-align: center;
}
.map-message p, .selected-shop p { margin: 0; }
.selected-shop {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px 18px;
  margin-top: 12px;
  padding: 14px 18px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-control);
  background: var(--bg-surface);
}
.selected-shop-address { min-width: 0; }
.selected-shop p { margin-top: 4px; color: var(--ink-secondary); overflow-wrap: anywhere; }
.selected-shop h2 { margin: 0; font-size: 1.125rem; overflow-wrap: anywhere; }
.map-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  justify-self: start;
  gap: 8px;
  padding: 8px 14px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-pill);
  background: var(--bg-espresso);
  color: var(--on-espresso);
  cursor: pointer;
  text-decoration: none;
}
.map-message .map-button { justify-self: center; }
.location-controls {
  position: absolute;
  top: 12px;
  right: 12px;
  display: grid;
  justify-items: end;
  gap: 8px;
  max-width: min(270px, calc(100% - 24px));
}
.locate-button {
  justify-self: end;
  min-height: 44px;
  background: var(--bg-surface);
  color: var(--ink-primary);
  box-shadow: var(--shadow-card);
  white-space: nowrap;
}
.locate-button:disabled { cursor: wait; }
.location-error, .map-empty {
  margin: 0;
  padding: 8px 12px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-control);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
  font-size: 0.875rem;
}
.location-error { color: var(--ink-secondary); }
.map-empty {
  position: absolute;
  right: 12px;
  bottom: 42px;
  left: 12px;
  width: fit-content;
  max-width: calc(100% - 24px);
}
.map-empty a { margin-left: 8px; font-weight: 600; }
@media (max-width: 720px) {
  .map-frame { height: clamp(290px, 48vh, 480px); }
}
</style>
