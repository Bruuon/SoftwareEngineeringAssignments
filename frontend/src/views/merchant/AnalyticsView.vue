<template>
  <div class="workspace-page merchant-analytics">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Business insights</p>
        <h1>经营数据看板</h1>
      </div>
      <div class="range-tabs" role="tablist" aria-label="统计周期">
        <button
          v-for="option in dayOptions"
          :key="option.value"
          type="button"
          class="range-pill"
          :class="{ active: days === option.value }"
          @click="selectDays(option.value)"
        >
          {{ option.label }}
        </button>
      </div>
    </header>

    <div class="toolbar">
      <div class="left">
        <el-select
          v-model="selectedShopId"
          class="shop-select"
          placeholder="选择要查看的店铺"
          @change="loadAnalytics"
        >
          <el-option
            v-for="shop in shops"
            :key="shop.id"
            :label="shop.shopName"
            :value="shop.id"
          />
        </el-select>
        <span class="hint">展示所选店铺近 {{ days }} 天营业额、订单履约趋势与热销商品排行</span>
      </div>
      <div class="actions">
        <el-button :loading="loading" @click="loadAnalytics">刷新数据</el-button>
      </div>
    </div>

    <div v-if="!shops.length && !loading && !loadError" class="empty">
      还没有创建店铺，请先前往「店铺管理」创建店铺后再查看经营数据。
    </div>

    <div v-else-if="loadError && !analytics" class="empty analytics-error" role="alert">
      <p>{{ loadError }}</p>
      <el-button type="primary" :loading="loading" @click="loadAnalytics">重新加载</el-button>
    </div>

    <template v-else-if="analytics">
      <section class="kpi-grid" aria-label="核心经营指标">
        <article class="kpi-card accent">
          <span class="kpi-label">今日营业额</span>
          <strong class="kpi-value">¥{{ formatMoney(analytics.todayTurnover) }}</strong>
          <span class="kpi-sub">今日有效订单 {{ analytics.todayOrders }} 单</span>
        </article>
        <article class="kpi-card">
          <span class="kpi-label">近 {{ analytics.days }} 天总营业额</span>
          <strong class="kpi-value">¥{{ formatMoney(analytics.totalTurnover) }}</strong>
          <span class="kpi-sub">有效订单 {{ analytics.validOrders }} / 总单 {{ analytics.totalOrders }}</span>
        </article>
        <article class="kpi-card">
          <span class="kpi-label">平均客单价</span>
          <strong class="kpi-value">¥{{ formatMoney(analytics.avgOrderAmount) }}</strong>
          <span class="kpi-sub">已取消 {{ analytics.cancelledOrders }} 单</span>
        </article>
        <article class="kpi-card">
          <span class="kpi-label">订单完成率</span>
          <strong class="kpi-value">{{ Number(analytics.completionRate || 0).toFixed(1) }}%</strong>
          <span class="kpi-sub">
            已完成 {{ analytics.completedOrders }} · 进行中 {{ analytics.pendingOrders }}
          </span>
        </article>
      </section>

      <section class="panel-grid">
        <article class="panel trend-panel">
          <div class="panel-head">
            <div>
              <h2>每日营业额趋势</h2>
              <p class="hint">按自然日汇总有效订单实付金额（不含已取消订单）</p>
            </div>
            <span class="panel-badge">峰值 ¥{{ formatMoney(maxDailyTurnover) }}</span>
          </div>
          <div class="trend-bars" role="img" aria-label="每日营业额柱状图">
            <div
              v-for="item in analytics.dailyTrends"
              :key="item.date"
              class="trend-col"
              :title="`${item.date}：营业额 ¥${formatMoney(item.turnover)}，有效 ${item.validOrders} 单`"
            >
              <span class="bar-value">
                {{ Number(item.turnover) > 0 ? `¥${Number(item.turnover).toFixed(0)}` : '' }}
              </span>
              <div class="bar-track">
                <div
                  class="bar-fill"
                  :style="{ height: `${barHeight(item.turnover)}%` }"
                />
              </div>
              <span class="bar-date">{{ shortDate(item.date) }}</span>
              <span class="bar-orders">{{ item.validOrders }}单</span>
            </div>
          </div>
        </article>

        <article class="panel top-panel">
          <div class="panel-head">
            <div>
              <h2>热销商品排行</h2>
              <p class="hint">按近 {{ analytics.days }} 天有效订单销量统计（前 8 名）</p>
            </div>
          </div>
          <div v-if="!analytics.topItems?.length" class="empty-inline">
            所选周期内暂无有效商品销量记录
          </div>
          <ol v-else class="top-list">
            <li v-for="(item, idx) in analytics.topItems" :key="`${item.itemType}-${item.itemName}`" class="top-row">
              <span class="rank-badge" :class="{ top3: idx < 3 }">{{ idx + 1 }}</span>
              <div class="top-meta">
                <div class="top-title">
                  <strong>{{ item.itemName }}</strong>
                  <span class="top-qty">{{ item.quantity }} 份 · ¥{{ formatMoney(item.salesAmount) }}</span>
                </div>
                <div class="top-bar-bg">
                  <div
                    class="top-bar-fg"
                    :style="{ width: `${topItemWidth(item.quantity)}%` }"
                  />
                </div>
              </div>
            </li>
          </ol>
        </article>
      </section>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getMerchantShopList } from '../../api/shop'
import { getMerchantShopAnalytics } from '../../api/order'

const dayOptions = [
  { label: '近 7 天', value: 7 },
  { label: '近 14 天', value: 14 },
  { label: '近 30 天', value: 30 },
]

const shops = ref([])
const selectedShopId = ref(null)
const days = ref(7)
const loading = ref(false)
const loadError = ref('')
const analytics = ref(null)

const maxDailyTurnover = computed(() => {
  const list = analytics.value?.dailyTrends || []
  return list.reduce((max, item) => Math.max(max, Number(item.turnover || 0)), 0)
})

const maxTopQuantity = computed(() => {
  const list = analytics.value?.topItems || []
  return list.reduce((max, item) => Math.max(max, Number(item.quantity || 0)), 0)
})

function formatMoney(value) {
  return Number(value || 0).toFixed(2)
}

function shortDate(dateStr) {
  return typeof dateStr === 'string' && dateStr.length >= 10 ? dateStr.slice(5) : dateStr
}

function barHeight(value) {
  const num = Number(value || 0)
  if (num <= 0 || maxDailyTurnover.value <= 0) return 4
  return Math.max(10, Math.round((num / maxDailyTurnover.value) * 100))
}

function topItemWidth(qty) {
  const num = Number(qty || 0)
  if (num <= 0 || maxTopQuantity.value <= 0) return 6
  return Math.max(10, Math.round((num / maxTopQuantity.value) * 100))
}

async function loadAnalytics() {
  if (!selectedShopId.value) return
  loading.value = true
  loadError.value = ''
  try {
    analytics.value = await getMerchantShopAnalytics(selectedShopId.value, days.value)
  } catch (err) {
    loadError.value = err?.message || '加载经营数据失败'
    ElMessage.error(loadError.value)
  } finally {
    loading.value = false
  }
}

function selectDays(nextDays) {
  if (days.value === nextDays) return
  days.value = nextDays
  loadAnalytics()
}

onMounted(async () => {
  loading.value = true
  try {
    const res = await getMerchantShopList()
    shops.value = Array.isArray(res) ? res : res?.records || []
    if (shops.value.length > 0) {
      const preferred = shops.value.find((s) => s.businessStatus === 1) || shops.value[0]
      selectedShopId.value = preferred.id
      await loadAnalytics()
    }
  } catch (err) {
    loadError.value = err?.message || '获取店铺列表失败'
    ElMessage.error(loadError.value)
  } finally {
    loading.value = false
  }
})
</script>

<style src="../../assets/workspace-pages.css"></style>

<style scoped>
.range-tabs {
  display: inline-flex;
  gap: 6px;
  padding: 4px;
  border: 1px solid var(--border-hairline);
  border-radius: 999px;
  background: var(--bg-surface);
}

.range-pill {
  padding: 6px 14px;
  border: none;
  border-radius: 999px;
  background: transparent;
  color: var(--ink-muted);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: background-color 0.16s ease, color 0.16s ease;
}

.range-pill.active {
  background: var(--accent, #c85524);
  color: #fff;
}

.analytics-error {
  display: grid;
  justify-items: center;
  gap: 12px;
  color: var(--status-clay);
}

.analytics-error p {
  margin: 0;
  font-weight: 600;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 16px;
}

.kpi-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 20px 22px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
}

.kpi-card.accent {
  border-color: color-mix(in srgb, var(--accent, #c85524) 28%, var(--border-hairline));
  background: linear-gradient(
    135deg,
    color-mix(in srgb, var(--accent, #c85524) 7%, var(--bg-surface)),
    var(--bg-surface)
  );
}

.kpi-label {
  font-size: 13px;
  color: var(--ink-muted);
}

.kpi-value {
  font-size: 28px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.03em;
  color: var(--ink-primary);
}

.kpi-sub {
  font-size: 12px;
  color: var(--ink-muted);
}

.panel-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr);
  gap: 18px;
}

.panel {
  padding: 20px 22px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
}

.panel-head {
  display: flex;
  align-items: start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
}

.panel-head h2 {
  margin: 0 0 4px;
  font-size: 16px;
}

.panel-badge {
  padding: 4px 10px;
  border-radius: 999px;
  background: var(--bg-subtle, #f6f2eb);
  color: var(--ink-secondary);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.trend-bars {
  display: grid;
  grid-auto-flow: column;
  grid-auto-columns: minmax(28px, 1fr);
  gap: 8px;
  align-items: end;
  height: 220px;
  padding-top: 12px;
  overflow-x: auto;
}

.trend-col {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
  height: 100%;
}

.bar-value {
  font-size: 11px;
  color: var(--ink-muted);
  min-height: 14px;
  font-variant-numeric: tabular-nums;
}

.bar-track {
  flex: 1;
  width: 100%;
  max-width: 34px;
  display: flex;
  align-items: flex-end;
  background: var(--bg-subtle, #f4efe6);
  border-radius: 8px;
  overflow: hidden;
}

.bar-fill {
  width: 100%;
  border-radius: 8px 8px 0 0;
  background: linear-gradient(180deg, var(--accent, #c85524), color-mix(in srgb, var(--accent, #c85524) 72%, #e68a4d));
  transition: height 0.25s ease;
}

.bar-date {
  font-size: 11px;
  color: var(--ink-secondary);
  font-variant-numeric: tabular-nums;
}

.bar-orders {
  font-size: 11px;
  color: var(--ink-muted);
}

.top-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.top-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.rank-badge {
  width: 24px;
  height: 24px;
  border-radius: 7px;
  display: grid;
  place-items: center;
  font-size: 12px;
  font-weight: 700;
  background: var(--bg-subtle, #f4efe6);
  color: var(--ink-secondary);
  flex: none;
}

.rank-badge.top3 {
  background: color-mix(in srgb, var(--accent, #c85524) 14%, transparent);
  color: var(--accent, #c85524);
}

.top-meta {
  flex: 1;
  min-width: 0;
}

.top-title {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
  font-size: 13px;
}

.top-title strong {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.top-qty {
  color: var(--ink-muted);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.top-bar-bg {
  height: 7px;
  border-radius: 999px;
  background: var(--bg-subtle, #f4efe6);
  overflow: hidden;
}

.top-bar-fg {
  height: 100%;
  border-radius: 999px;
  background: var(--accent, #c85524);
}

.empty-inline {
  padding: 42px 12px;
  text-align: center;
  color: var(--ink-muted);
  font-size: 13px;
}

@media (max-width: 900px) {
  .panel-grid {
    grid-template-columns: 1fr;
  }
}
</style>
