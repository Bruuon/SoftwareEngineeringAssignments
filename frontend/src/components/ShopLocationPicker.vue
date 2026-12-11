<template>
  <section class="location-picker" aria-label="在高德地图上选点">
    <div class="place-search">
      <el-input
        v-model="keyword"
        aria-label="搜索店铺位置"
        placeholder="输入城市和店铺地址"
        :disabled="!ready"
        @keydown.enter.prevent.stop="search"
      />
      <el-button :loading="searching" :disabled="!ready" @click="search">搜索</el-button>
    </div>
    <p v-if="searchMessage" class="hint" role="status">{{ searchMessage }}</p>
    <ul v-if="places.length" class="places">
      <li v-for="place in places" :key="place.id">
        <button type="button" @click="choosePlace(place)">
          <strong>{{ place.name }}</strong>
          <span>{{ place.address }}</span>
        </button>
      </li>
    </ul>

    <div class="map-frame">
      <div ref="mapElement" class="map-canvas" />
      <div v-if="error" class="map-message" role="alert">
        <span>{{ error }}</span>
        <el-button @click="initMap">重试</el-button>
      </div>
      <div v-else-if="!ready" class="map-message" role="status">正在加载地图</div>
    </div>

    <div v-if="ready" class="location-actions">
      <span class="hint">点击地图选点，或拖动图钉微调</span>
      <el-button v-if="markerPositioned" size="small" @click="confirmPosition">
        确认当前图钉
      </el-button>
    </div>
    <div v-if="suggestedAddress" class="suggested-address">
      <span>{{ suggestedAddress }}</span>
      <el-button link type="primary" @click="useSuggestedAddress">使用此地址</el-button>
    </div>
  </section>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { BEIYANGYUAN_CENTER, loadAMap, lookupMapAddress, mapCoordinates, mapLifecycle, searchMapPlaces } from '@/utils/amap'

const props = defineProps({
  longitude: { type: Number, default: null },
  latitude: { type: Number, default: null },
})
const emit = defineEmits(['select'])

const mapElement = ref(null)
const keyword = ref('')
const places = ref([])
const searching = ref(false)
const searchMessage = ref('')
const error = ref('')
const ready = ref(false)
const markerPositioned = ref(false)
const suggestedAddress = ref('')
let amap
let map
let lifecycle
let marker
let selection = 0
let mounted = true

function setMarker(longitude, latitude) {
  const position = [longitude, latitude]
  if (marker) {
    marker.setPosition(position)
  } else {
    marker = new amap.Marker({ position, draggable: true, anchor: 'bottom-center' })
    marker.setDraggable(true)
    marker.on('dragend', onMarkerDragEnd)
    map.add(marker)
  }
  markerPositioned.value = true
}

async function choosePosition(lngLat) {
  const id = ++selection
  suggestedAddress.value = ''
  places.value = []
  const coordinates = mapCoordinates(lngLat)
  setMarker(coordinates.longitude, coordinates.latitude)
  emit('select', coordinates)
  try {
    const address = await lookupMapAddress(amap, coordinates)
    if (mounted && id === selection) suggestedAddress.value = address
  } catch {
    // 已确认的图钉仍然有效，经营地址可以在表单里手动填写。
  }
}

function onMarkerDragEnd() {
  choosePosition(marker.getPosition())
}

function onMapClick({ lnglat }) {
  choosePosition(lnglat)
}

function destroyMap() {
  marker?.off('dragend', onMarkerDragEnd)
  map?.off('click', onMapClick)
  lifecycle?.destroy()
  lifecycle = null
  marker = null
  map = null
}

function confirmPosition() {
  emit('select', mapCoordinates(marker.getPosition()))
}

function useSuggestedAddress() {
  emit('select', { ...mapCoordinates(marker.getPosition()), address: suggestedAddress.value })
  suggestedAddress.value = ''
}

function choosePlace(place) {
  selection += 1
  suggestedAddress.value = ''
  places.value = []
  const { address, longitude, latitude } = place
  setMarker(longitude, latitude)
  map.setZoomAndCenter(17, [longitude, latitude])
  emit('select', { address, longitude, latitude })
}

async function search() {
  const query = keyword.value.trim()
  if (!query || !ready.value || searching.value) return
  const selectionAtSearch = selection
  searching.value = true
  searchMessage.value = ''
  places.value = []
  try {
    const results = await searchMapPlaces(amap, query)
    if (!mounted || selectionAtSearch !== selection || query !== keyword.value.trim()) return
    places.value = results
    if (!results.length) searchMessage.value = '没有找到相关地点，请换用更完整的地址'
  } catch {
    if (mounted) searchMessage.value = '地点搜索失败，请重试或直接在地图上选点'
  } finally {
    searching.value = false
  }
}

async function initMap() {
  error.value = ''
  try {
    amap = await loadAMap()
    if (!mounted) return
    const { longitude, latitude } = props
    const hasLocation = longitude != null && latitude != null
    map = new amap.Map(mapElement.value, {
      center: hasLocation ? [longitude, latitude] : BEIYANGYUAN_CENTER,
      zoom: hasLocation ? 16 : 12,
    })
    lifecycle = mapLifecycle(map)
    await lifecycle.ready
    if (!mounted) return
    if (hasLocation) setMarker(longitude, latitude)
    map.on('click', onMapClick)
    ready.value = true
  } catch (cause) {
    destroyMap()
    if (mounted) error.value = cause.message || '地图加载失败，请重试'
  }
}

onMounted(initMap)
onBeforeUnmount(() => {
  mounted = false
  destroyMap()
})
</script>

<style scoped>
.location-picker { width: 100%; }
.place-search, .location-actions, .suggested-address {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.place-search .el-input { flex: 1 1 170px; }
.map-frame {
  position: relative;
  height: clamp(205px, 36vh, 300px);
  margin-block: 8px;
  overflow: hidden;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-control);
  background: var(--bg-subtle);
}
.map-canvas, .map-message { position: absolute; inset: 0; }
.map-message {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 12px;
  background: var(--bg-subtle);
  text-align: center;
}
.places { max-height: 168px; overflow: auto; margin: 8px 0 0; padding: 0; list-style: none; }
.places button {
  display: grid;
  width: 100%;
  padding: 8px 10px;
  border: 0;
  border-bottom: 1px solid var(--border-hairline);
  background: var(--bg-subtle);
  color: var(--ink-primary);
  cursor: pointer;
  text-align: left;
}
.places button:hover, .places button:focus-visible { background: var(--rail-bg); }
.places span, .suggested-address { color: var(--ink-secondary); }
</style>
