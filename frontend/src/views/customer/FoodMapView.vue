<template>
  <section class="food-map" aria-labelledby="food-map-title">
    <header class="map-heading">
      <h1 id="food-map-title">美食地图</h1>
    </header>
    <div class="map-layout" :class="{ 'has-shops': shops.length }">
      <div class="map-frame">
        <div ref="mapElement" class="map-canvas" role="region" aria-label="店铺位置地图" />
        <div v-if="loading" class="map-message" role="status">正在加载美食地图</div>
        <div v-else-if="error" class="map-message" role="alert">
          <p>{{ error }}</p>
          <button type="button" class="map-button" @click="load">重试</button>
        </div>
        <div v-else-if="!shops.length" class="map-message" role="status">
          <p>暂无已标注位置的店铺</p>
          <RouterLink class="map-button" to="/customer/shops">浏览店铺</RouterLink>
        </div>
      </div>

      <aside v-if="shops.length" class="shop-panel" aria-label="地图店铺">
        <div v-if="selectedShop" class="selected-shop" aria-live="polite">
          <div class="selected-name">
            <h2>{{ selectedShop.shopName }}</h2>
            <span class="shop-status" :class="{ open: selectedShop.businessStatus === 1 }">
              {{ businessStatusLabel[selectedShop.businessStatus] }}
            </span>
          </div>
          <p>{{ selectedShop.address }}</p>
          <RouterLink class="map-button detail-link" :to="`/customer/shops/${selectedShop.id}`">
            查看店铺详情 <AppIcon name="arrow-right" :size="16" />
          </RouterLink>
        </div>
        <h2 class="shop-list-title">地图上的店铺 <span>{{ shops.length }} 家</span></h2>
        <ul class="map-shop-list">
          <li v-for="shop in shops" :key="shop.id">
            <button
              type="button"
              :aria-pressed="selectedShop?.id === shop.id"
              @click="selectShop(shop)"
            >
              <AppIcon name="map-pin" :size="18" />
              <span>{{ shop.shopName }}</span>
              <small>{{ businessStatusLabel[shop.businessStatus] }}</small>
            </button>
          </li>
        </ul>
      </aside>
    </div>
  </section>
</template>

<script setup>
import { nextTick, onMounted, onUnmounted, ref } from 'vue'
import { getShopMapPoints } from '@/api/customerShop'
import AppIcon from '@/components/ui/AppIcon.vue'
import { loadAMap } from '@/utils/amap'

const mapElement = ref(null)
const shops = ref([])
const selectedShop = ref(null)
const loading = ref(true)
const error = ref('')
const businessStatusLabel = ['休息中', '营业中', '临时闭店']
let map
let mounted = true

const position = (shop) => [Number(shop.longitude), Number(shop.latitude)]

function selectShop(shop) {
  selectedShop.value = shop
  map?.panTo(position(shop))
}

function destroyMap() {
  map?.destroy()
  map = null
}

async function load() {
  loading.value = true
  error.value = ''
  selectedShop.value = null
  destroyMap()
  try {
    const points = await getShopMapPoints()
    if (!mounted) return
    shops.value = points ?? []
    if (!shops.value.length) return

    const amap = await loadAMap()
    await nextTick()
    if (!mounted) return
    map = new amap.Map(mapElement.value, { center: position(shops.value[0]), zoom: 15 })
    const markers = shops.value.map((shop) => {
      const marker = new amap.Marker({
        position: position(shop),
        title: shop.shopName,
        anchor: 'bottom-center',
      })
      marker.on('click', () => selectShop(shop))
      return marker
    })
    map.add(markers)
    if (markers.length > 1) map.setFitView(markers, true, [48, 48, 48, 48], 16)
  } catch (cause) {
    destroyMap()
    if (mounted) error.value = cause.message || '地图加载失败，请重试'
  } finally {
    if (mounted) loading.value = false
  }
}

onMounted(load)
onUnmounted(() => {
  mounted = false
  destroyMap()
})
</script>

<style scoped>
.map-heading { margin-bottom: 20px; }
.map-heading h1 { margin: 0; font-size: clamp(2rem, 4vw, 3rem); }
.map-layout { display: grid; gap: 16px; }
.map-layout.has-shops { grid-template-columns: minmax(0, 1fr) minmax(245px, 295px); }
.map-frame, .shop-panel {
  position: relative;
  min-width: 0;
  overflow: hidden;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-subtle);
}
.map-frame { height: clamp(375px, 65vh, 650px); }
.map-canvas, .map-message { position: absolute; inset: 0; }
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
.shop-panel { display: flex; flex-direction: column; max-height: clamp(375px, 65vh, 650px); }
.selected-shop {
  display: grid;
  gap: 10px;
  padding: 18px;
  border-bottom: 1px solid var(--border-hairline);
}
.selected-shop p { color: var(--ink-secondary); overflow-wrap: anywhere; }
.selected-name {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.selected-name h2 { margin: 0; font-size: 1.125rem; overflow-wrap: anywhere; }
.shop-status, .shop-list-title span { color: var(--ink-secondary); font-size: 0.8rem; }
.shop-status.open { font-weight: 600; color: var(--ink-primary); }
.shop-list-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 0;
  padding: 16px 18px 10px;
  font-size: 1rem;
}
.map-shop-list { overflow: auto; margin: 0; padding: 0 10px 10px; list-style: none; }
.map-shop-list button {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 12px 8px;
  border: 0;
  border-radius: var(--radius-control);
  background: transparent;
  color: var(--ink-primary);
  cursor: pointer;
  text-align: left;
}
.map-shop-list button span { overflow-wrap: anywhere; }
.map-shop-list button small { color: var(--ink-secondary); }
.map-shop-list button[aria-pressed='true'], .map-shop-list button:hover {
  background: var(--rail-bg);
}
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
@media (max-width: 720px) {
  .map-layout.has-shops { grid-template-columns: minmax(0, 1fr); }
  .map-frame { height: clamp(290px, 48vh, 480px); }
  .shop-panel { max-height: none; }
  .map-shop-list { max-height: 240px; }
}
</style>
