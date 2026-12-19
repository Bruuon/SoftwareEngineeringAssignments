<template>
  <div class="point-mall">
    <section class="panel point-mall-section" aria-label="积分商城" :aria-busy="loading || redeeming">
      <header class="section-head">
        <h2>积分商城</h2>
        <span v-if="balance !== null" class="numeric">可用积分 {{ balance }}</span>
      </header>

      <p v-if="receipt" class="redemption-notice" role="status">
        兑换成功，凭兑换码 <strong>{{ receipt.redemptionNo }}</strong> 到{{ receipt.pickupLocation }}领取。
      </p>
      <div v-if="loadError" class="point-mall-actions">
        <p class="error" role="alert">{{ loadError }}</p>
        <button type="button" class="action" @click="load(requestedPage)">重试</button>
      </div>
      <p v-if="redeemError" class="error" role="alert">{{ redeemError }}</p>

      <p v-if="loading && balance === null" class="state">正在加载积分商品…</p>
      <p v-else-if="!loading && !loadError && !goods.length" class="state">暂无可兑换商品</p>

      <div v-if="goods.length" class="point-mall-goods">
        <article v-for="item in goods" :key="item.id" class="point-mall-item">
          <h3>{{ item.name }}</h3>
          <p v-if="item.description" class="meta">{{ item.description }}</p>
          <p class="meta">领取地点 {{ item.pickupLocation }}</p>
          <div class="point-mall-actions">
            <div>
              <strong class="numeric">{{ item.pointsPrice }} 积分</strong>
              <span class="meta">库存 {{ item.stock }}</span>
            </div>
            <button
              type="button"
              class="action primary"
              :disabled="loading || redeeming || item.stock <= 0 || balance < item.pointsPrice"
              @click="redeem(item)"
            >
              {{ item.stock <= 0 ? '已售罄' : balance < item.pointsPrice ? '积分不足' : '兑换' }}
            </button>
          </div>
        </article>
      </div>
    </section>

    <section class="panel point-mall-section" aria-label="我的兑换记录" :aria-busy="loading">
      <h2>我的兑换记录</h2>
      <p v-if="loading && !records.length" class="state">正在加载兑换记录…</p>
      <p v-else-if="!loadError && !records.length" class="state">暂无兑换记录</p>
      <ul v-if="records.length" class="redemption-list">
        <li v-for="item in records" :key="item.redemptionNo">
          <div>
            <strong>{{ item.goodsName }}</strong>
            <p v-if="item.pickupLocation" class="meta">
              凭兑换码 <span class="numeric">{{ item.redemptionNo }}</span> 到{{ item.pickupLocation }}领取
            </p>
            <p v-else class="meta">兑换码 {{ item.redemptionNo }}</p>
            <p class="meta numeric">{{ formatTime(item.createdAt) }}</p>
          </div>
          <span class="numeric">{{ item.points }} 积分</span>
        </li>
      </ul>
      <nav v-if="pageCount > 1" class="point-mall-pagination" aria-label="兑换记录分页">
        <button type="button" class="action" :disabled="page <= 1 || loading" @click="load(page - 1)">
          上一页
        </button>
        <span class="meta" aria-live="polite">第 {{ page }} / {{ pageCount }} 页</span>
        <button type="button" class="action" :disabled="page >= pageCount || loading" @click="load(page + 1)">
          下一页
        </button>
      </nav>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import {
  getPointBalance,
  getPointGoods,
  getPointRedemptions,
  redeemPointGoods,
} from '../../api/points'
import { newRequestId } from '../../utils/coupon'

const PAGE_SIZE = 10
const balance = ref(null)
const goods = ref([])
const records = ref([])
const receipt = ref(null)
const loading = ref(false)
const redeeming = ref(false)
const loadError = ref('')
const redeemError = ref('')
const requestedPage = ref(1)
const page = ref(1)
const total = ref(0)
const pendingRequests = new Map()
const pageCount = computed(() => Math.ceil(total.value / PAGE_SIZE))

async function load(nextPage) {
  if (loading.value) return

  requestedPage.value = nextPage
  loading.value = true
  loadError.value = ''
  try {
    const [account, catalog, redemptions] = await Promise.all([
      getPointBalance(),
      getPointGoods(),
      getPointRedemptions({ page: nextPage, pageSize: PAGE_SIZE }),
    ])
    balance.value = account.availablePoints
    goods.value = catalog
    records.value = redemptions.records
    page.value = redemptions.page
    total.value = redemptions.total
  } catch (error) {
    loadError.value = error?.message || '积分商城加载失败'
  } finally {
    loading.value = false
  }
}

async function redeem(item) {
  if (loading.value || redeeming.value || item.stock <= 0 || balance.value < item.pointsPrice) return

  redeeming.value = true
  redeemError.value = ''
  receipt.value = null
  const requestId = pendingRequests.get(item.id) ?? newRequestId()
  pendingRequests.set(item.id, requestId)
  try {
    receipt.value = await redeemPointGoods({ goodsId: item.id, requestId })
    pendingRequests.delete(item.id)
    await load(1)
  } catch (error) {
    redeemError.value = error?.message || '兑换失败，请重试'
  } finally {
    redeeming.value = false
  }
}

const formatTime = (value) => value?.replace('T', ' ').slice(0, 19) || '—'

onMounted(() => load(1))
</script>

<style scoped>
.point-mall {
  display: grid;
  gap: 20px;
}

.point-mall-section {
  display: grid;
  gap: 18px;
  padding: 24px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
}

.point-mall-section h2 {
  color: var(--ink-primary);
  font-size: 18px;
  font-weight: 700;
}

.point-mall .section-head > span.numeric {
  padding: 6px 14px;
  border-radius: var(--radius-pill);
  background: var(--accent-amber-soft);
  color: var(--ink-primary);
  font-size: 13px;
  font-weight: 700;
}

.point-mall-item {
  display: grid;
  gap: 10px;
  align-content: space-between;
}

.point-mall .section-head,
.point-mall-actions,
.point-mall-pagination,
.redemption-list li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.point-mall-goods {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 248px), 1fr));
  gap: 16px;
}

.point-mall-item,
.redemption-list li {
  padding: 18px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-control);
  background: var(--bg-canvas);
  transition:
    border-color 180ms var(--ease-out),
    box-shadow 180ms var(--ease-out),
    transform 180ms var(--ease-out);
}

.point-mall-item:hover {
  border-color: var(--border-strong);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
  transform: translateY(-1px);
}

.point-mall-item h3 {
  color: var(--ink-primary);
  font-size: 16px;
  font-weight: 700;
}

.point-mall :is(h2, h3, p) {
  margin: 0;
}

.meta {
  color: var(--ink-muted);
  font-size: 13px;
}

.point-mall-actions strong.numeric {
  color: var(--accent-terracotta);
  font-size: 16px;
  font-weight: 700;
}

.point-mall-actions div,
.redemption-list {
  display: grid;
  gap: 10px;
}

.redemption-list {
  padding: 0;
  margin: 0;
  list-style: none;
}

.redemption-list li > span.numeric {
  padding: 4px 12px;
  border-radius: var(--radius-pill);
  background: var(--bg-subtle);
  color: var(--ink-primary);
  font-size: 13px;
  font-weight: 700;
}

.action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 36px;
  padding: 0 18px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
  color: var(--ink-primary);
  font-size: 13px;
  font-weight: 700;
  transition:
    background-color 180ms var(--ease-out),
    border-color 180ms var(--ease-out);
}

.action.primary:not(:disabled) {
  border-color: var(--accent-amber);
  background: var(--accent-amber);
  color: var(--on-amber);
}

.action.primary:not(:disabled):hover {
  border-color: var(--accent-amber-hover);
  background: var(--accent-amber-hover);
}

.action:not(.primary):not(:disabled):hover {
  border-color: var(--ink-primary);
  background: var(--bg-subtle);
}

.action:disabled {
  background: var(--bg-subtle);
  border-color: var(--border-hairline);
  color: var(--ink-muted);
}

.redemption-notice {
  padding: 12px 16px;
  border-radius: var(--radius-control);
  background: var(--status-sage-bg);
  color: var(--status-sage);
  font-size: 14px;
}

.error {
  padding: 10px 14px;
  border-radius: var(--radius-control);
  background: var(--status-clay-bg);
  color: var(--status-clay);
  font-size: 13px;
  font-weight: 600;
}

.state {
  padding: 28px 16px;
  border-radius: var(--radius-control);
  background: var(--bg-canvas);
  color: var(--ink-muted);
  font-size: 14px;
  text-align: center;
}

.redemption-notice,
.redemption-list p {
  overflow-wrap: anywhere;
}

.point-mall-pagination {
  justify-content: flex-end;
}
</style>
