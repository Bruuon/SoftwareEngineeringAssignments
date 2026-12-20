<template>
  <div class="customer-page discover">
    <section class="hero" aria-labelledby="discover-heading">
      <div class="hero-copy">
        <p class="hero-kicker">CRAVING SOMETHING GOOD?</p>
        <h2 id="discover-heading">今天，想吃点什么？</h2>
        <button type="button" class="action primary" @click="browseShops">
          探索店铺 <AppIcon name="arrow-right" :size="16" />
        </button>
      </div>
      <DiscoveryArtwork class="hero-image" />
    </section>

    <div ref="directory" class="directory">
      <div class="header">
        <div>
          <span class="eyebrow">DISCOVER &amp; ORDER</span>
          <h1>浏览店铺</h1>
        </div>
        <div class="toolbar">
          <form class="shop-search" role="search" @submit.prevent="submitSearch">
            <AppIcon name="search" :size="16" class="search-icon" />
            <input
              v-model="searchInput"
              type="search"
              placeholder="搜索店铺名称、地址或特色"
              aria-label="搜索店铺"
            />
            <button
              v-if="searchInput || activeKeyword"
              type="button"
              class="search-clear"
              aria-label="清空搜索"
              @click="clearSearch"
            >
              <AppIcon name="close" :size="14" />
            </button>
            <button type="submit" class="search-submit">搜索</button>
          </form>
          <div class="filters" aria-label="店铺筛选">
            <button
              v-for="filter in filters"
              :key="filter.key"
              type="button"
              :aria-pressed="activeFilters.includes(filter.key)"
              :title="filter.hint"
              @click="toggleFilter(filter.key)"
            >
              <AppIcon :name="filter.icon" :size="15" />
              {{ filter.label }}
            </button>
          </div>
        </div>
      </div>

      <div v-if="failedPages.length" class="load-error" role="alert">
        <span>{{ failedPages[0].error }}</span>
        <button type="button" class="action" @click="loadPages(failedPages)">重试</button>
      </div>
      <div v-if="loading && !shops.length" class="state" role="status">加载中</div>
      <div v-else-if="!shops.length && !failedPages.length && activeKeyword" class="state">
        <p>没有找到与「{{ activeKeyword }}」相关的店铺</p>
        <button type="button" class="action" @click="clearSearch">清空搜索</button>
      </div>
      <el-empty v-else-if="!shops.length && !failedPages.length" description="暂无店铺">
        <template #image><AppIcon name="store" :size="30" /></template>
      </el-empty>
      <div v-else-if="shops.length && !visibleShops.length" class="state">
        <p>{{ morePages.length ? '已加载的店铺里没有符合条件的店铺' : '没有符合条件的店铺' }}</p>
        <button type="button" class="action" @click="activeFilters = []">清除筛选</button>
      </div>
      <div v-else class="shop-grid">
        <article
          v-for="shop in visibleShops"
          :key="shop.id"
          class="shop-card"
          :class="{ enterable: shop.businessStatus === 1 }"
          @click="enterShop(shop)"
        >
          <div class="shop-cover">
            <img
              v-if="shop.logo && !hiddenLogos[shop.id]"
              :src="normalizeImagePath(shop.logo)"
              :alt="shop.shopName"
              loading="lazy"
              @error="hiddenLogos[shop.id] = true"
            />
            <div v-else class="shop-mark" aria-hidden="true">
              <AppIcon name="utensils" :size="27" />
              <span>{{ shop.shopName?.slice(0, 1) }}</span>
            </div>
            <span class="shop-status" :class="{ open: shop.businessStatus === 1 }">
              <i aria-hidden="true"></i>{{ businessStatuses[shop.businessStatus] }}
            </span>
          </div>
          <div class="shop-info">
            <div class="shop-title">
              <h2>{{ shop.shopName }}</h2>
              <span class="rating numeric">
                <AppIcon name="star" :size="13" />
                {{ shop.rating ?? '暂无评分' }}
              </span>
            </div>
            <p class="meta">
              <span v-if="shop.minOrderAmount != null">起送 ￥{{ shop.minOrderAmount }} · </span>
              <span v-if="shop.deliveryFee != null">配送 ￥{{ shop.deliveryFee }} · </span>
              {{ shop.address }}
            </p>
            <div class="shop-foot">
              <div class="shop-contact">
                <p v-if="shop.description" class="desc">{{ shop.description }}</p>
                <a v-if="shop.phone" class="meta" :href="'tel:' + shop.phone" @click.stop>
                  {{ shop.phone }}
                </a>
              </div>
              <button
                type="button"
                class="icon-action"
                :disabled="shop.businessStatus !== 1"
                :aria-label="`进入店铺 · ${shop.shopName}`"
                @click.stop="enterShop(shop)"
              >
                <span class="visually-hidden">进入店铺</span>
                <AppIcon name="arrow-right" :size="18" />
              </button>
            </div>
          </div>
        </article>
      </div>
      <div v-if="morePages.length && shops.length" class="load-more">
        <button type="button" class="action" :disabled="loading" @click="loadPages(morePages)">
          {{ loading ? '正在加载' : '加载更多店铺' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, getCurrentInstance, onMounted, reactive, ref } from 'vue'
import { getShops } from '../../api/customerShop'
import AppIcon from '../../components/ui/AppIcon.vue'
import DiscoveryArtwork from './DiscoveryArtwork.vue'
import './customer.css'

const instance = getCurrentInstance()
const directory = ref(null)
const hiddenLogos = ref({})
const businessStatuses = { 1: '营业中', 0: '休息中', 2: '临时闭店' }
const pageSize = 10
const catalogPages = reactive(
  [1, 0, 2].map((status) => ({
    status,
    records: [],
    nextPage: 1,
    hasMore: true,
    pending: false,
    error: '',
  })),
)
const activeFilters = ref([])
const searchInput = ref('')
const activeKeyword = ref('')
let requestVersion = 0
const filters = [
  {
    key: 'open',
    label: '营业中',
    icon: 'store',
    matches: (shop) => shop.businessStatus === 1,
  },
  {
    key: 'delivery',
    label: '免配送费',
    icon: 'truck',
    matches: (shop) => shop.deliveryFee != null && Number(shop.deliveryFee) === 0,
  },
  {
    key: 'minimum',
    label: '低起送价',
    hint: '起送价不超过 20 元',
    icon: 'bag',
    matches: (shop) => shop.minOrderAmount != null && Number(shop.minOrderAmount) <= 20,
  },
]

const selectedPages = computed(() =>
  activeFilters.value.includes('open')
    ? catalogPages.filter((group) => group.status === 1)
    : catalogPages,
)
const loading = computed(() => selectedPages.value.some((group) => group.pending))
const failedPages = computed(() => selectedPages.value.filter((group) => group.error))
const morePages = computed(() =>
  selectedPages.value.filter((group) => group.hasMore && !group.error),
)
const shops = computed(() => {
  const byId = new Map()
  for (const group of selectedPages.value) {
    for (const shop of group.records) {
      byId.set(shop.id, shop)
    }
  }
  return [...byId.values()]
})

const visibleShops = computed(() =>
  shops.value.filter((shop) =>
    filters.every((filter) => !activeFilters.value.includes(filter.key) || filter.matches(shop)),
  ),
)

function toggleFilter(key) {
  if (activeFilters.value.includes(key)) {
    activeFilters.value = activeFilters.value.filter((item) => item !== key)
  } else {
    activeFilters.value = [...activeFilters.value, key]
  }
}

function browseShops() {
  const reduceMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
  directory.value?.scrollIntoView?.({ behavior: reduceMotion ? 'instant' : 'smooth' })
}

async function loadPage(group, version = requestVersion) {
  if (group.pending || !group.hasMore) {
    return
  }

  group.pending = true
  group.error = ''
  try {
    const params = { status: group.status, page: group.nextPage, pageSize }
    if (activeKeyword.value) {
      params.keyword = activeKeyword.value
    }
    const page = await getShops(params)
    if (version !== requestVersion) {
      return
    }
    const records = page?.records || []
    group.records.push(...records.filter((shop) => shop.businessStatus === group.status))
    group.hasMore = records.length > 0 && group.nextPage * pageSize < Number(page?.total)
    group.nextPage += 1
  } catch (error) {
    if (version !== requestVersion) {
      return
    }
    group.error = error?.message || `${businessStatuses[group.status]}店铺加载失败`
  } finally {
    if (version === requestVersion) {
      group.pending = false
    }
  }
}

function loadPages(groups) {
  const version = requestVersion
  return Promise.all(groups.map((group) => loadPage(group, version)))
}

function resetAndLoad() {
  requestVersion += 1
  for (const group of catalogPages) {
    group.records = []
    group.nextPage = 1
    group.hasMore = true
    group.pending = false
    group.error = ''
  }
  return loadPages(catalogPages)
}

function submitSearch() {
  const normalized = searchInput.value.trim()
  searchInput.value = normalized
  if (normalized === activeKeyword.value) {
    return
  }
  activeKeyword.value = normalized
  resetAndLoad()
}

function clearSearch() {
  searchInput.value = ''
  if (!activeKeyword.value) {
    return
  }
  activeKeyword.value = ''
  resetAndLoad()
}

function enterShop(shop) {
  if (shop.businessStatus === 1) {
    instance?.proxy?.$router?.push(`/customer/shops/${shop.id}`)
  }
}

function normalizeImagePath(path) {
  if (/^(https?:)?\/\//.test(path) || path.startsWith('/')) {
    return path
  }
  return `/${path}`
}

onMounted(() => loadPages(catalogPages))
</script>

<style scoped>
.hero {
  position: relative;
  display: flex;
  align-items: center;
  isolation: isolate;
  min-height: 240px;
  padding: 28px 32px;
  overflow: hidden;
  border-radius: 24px;
  background: var(--bg-espresso);
  color: var(--on-espresso);
}

.hero-copy {
  padding-left: 10px;
}

.hero-kicker {
  color: var(--accent-amber);
  font-size: clamp(13px, 1.8vw, 20px);
  font-weight: 700;
  letter-spacing: 0.1em;
}

.hero h2 {
  margin: 8px 0 26px;
  font-size: clamp(25px, 3.6vw, 43px);
  font-weight: 700;
  line-height: 1.25;
  letter-spacing: -0.045em;
}

.hero-image {
  position: absolute;
  z-index: -1;
  top: 0;
  right: 0;
  width: 48%;
  height: 100%;
}

.directory {
  margin-top: 32px;
  scroll-margin-top: 86px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 12px;
}

.shop-search {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: min(300px, 100%);
  min-height: 38px;
  padding: 3px 4px 3px 12px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
}

.shop-search:focus-within {
  border-color: var(--bg-espresso);
  box-shadow: 0 0 0 2px var(--accent-amber-soft);
}

.search-icon {
  color: var(--ink-muted);
}

.shop-search input {
  flex: 1;
  min-width: 0;
  border: 0;
  outline: none;
  background: transparent;
  color: var(--ink-primary);
  font: inherit;
  font-size: 13px;
}

.shop-search input::placeholder {
  color: var(--ink-muted);
}

.shop-search input::-webkit-search-cancel-button,
.shop-search input::-webkit-search-decoration {
  -webkit-appearance: none;
  appearance: none;
  display: none;
}

.search-clear {
  display: grid;
  place-items: center;
  width: 24px;
  height: 24px;
  padding: 0;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: var(--ink-secondary);
  cursor: pointer;
}

.search-clear:hover {
  background: var(--bg-subtle);
}

.search-submit {
  min-height: 30px;
  padding: 0 14px;
  border: 0;
  border-radius: var(--radius-pill);
  background: var(--bg-espresso);
  color: var(--on-espresso);
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.filters,
.shop-title,
.shop-foot,
.rating,
.shop-status {
  display: flex;
  align-items: center;
}

.filters {
  gap: 8px;
  flex-wrap: wrap;
}

.filters button {
  display: flex;
  align-items: center;
  gap: 6px;
  min-height: 34px;
  padding: 5px 12px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--ink-secondary);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}

.filters button[aria-pressed='true'] {
  background: var(--bg-espresso);
  color: var(--on-espresso);
}

.shop-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(320px, 100%), 1fr));
  gap: 20px;
}

.shop-card {
  min-width: 0;
  padding: 14px;
  border: 1px solid var(--border-hairline);
  border-radius: 20px;
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
  transition: transform 230ms var(--ease-out);
}

.shop-card.enterable {
  cursor: pointer;
}

@media (hover: hover) {
  .shop-card.enterable:hover {
    transform: translateY(-3px);
  }
}

.shop-cover {
  position: relative;
  display: grid;
  place-items: center;
  height: 176px;
  overflow: hidden;
  border-radius: 14px;
  background: var(--bg-subtle);
}

.shop-cover img {
  position: absolute;
  inset: 0;
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.shop-mark {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 3px;
  width: 96px;
  height: 96px;
  border: 1px solid var(--border-strong);
  border-radius: 50%;
  color: var(--ink-secondary);
}

.shop-mark span {
  font-size: 24px;
  font-weight: 600;
}

.shop-status {
  position: absolute;
  top: 10px;
  right: 10px;
  gap: 6px;
  padding: 5px 9px;
  border-radius: var(--radius-pill);
  backdrop-filter: blur(10px);
  background: rgba(250, 247, 242, 0.9);
  color: var(--ink-secondary);
  font-size: 11px;
  font-weight: 600;
}

.shop-status i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.shop-status.open {
  color: var(--status-sage);
}

.shop-info {
  padding: 15px 3px 1px;
}

.shop-title,
.shop-foot {
  justify-content: space-between;
  gap: 10px;
}

.shop-title h2 {
  font-size: 18px;
  font-weight: 600;
}

.rating {
  flex: none;
  gap: 4px;
  padding: 4px 7px;
  border-radius: var(--radius-pill);
  background: var(--accent-amber-soft);
  color: var(--ink-secondary);
  font-size: 11px;
}

.rating svg {
  color: var(--accent-amber-hover);
}

.shop-info .meta {
  margin-top: 5px;
}

.shop-foot {
  margin-top: 14px;
}

.shop-foot .desc {
  color: var(--ink-secondary);
}

.shop-contact {
  min-width: 0;
  overflow-wrap: anywhere;
}

.load-error,
.load-more {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 14px;
}

.load-error {
  color: var(--status-clay);
}

.state .action {
  margin-top: 12px;
}

@media (max-width: 640px) {
  .hero {
    min-height: 190px;
    padding: 22px 18px;
  }

  .hero-copy {
    max-width: 68%;
    padding-left: 0;
  }

  .hero-image {
    right: -12%;
    width: 45%;
  }

  .hero-kicker {
    max-width: 180px;
    font-size: 12px;
  }

  .hero h2 {
    font-size: 24px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .shop-card {
    transition: none;
  }
}
</style>
