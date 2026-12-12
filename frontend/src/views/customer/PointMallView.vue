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
.point-mall,
.point-mall-section,
.point-mall-item {
  display: grid;
  gap: 1rem;
}

.point-mall .section-head,
.point-mall-actions,
.point-mall-pagination,
.redemption-list li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
}

.point-mall-goods {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 16rem), 1fr));
  gap: 1rem;
}

.point-mall-item,
.redemption-list li {
  padding: 1rem;
  border: 1px solid color-mix(in srgb, currentColor 15%, transparent);
  border-radius: 0.75rem;
}

.point-mall-actions div,
.redemption-list {
  display: grid;
  gap: 0.5rem;
}

.point-mall :is(h2, h3, p) {
  margin: 0;
}

.redemption-list {
  padding: 0;
  margin: 0;
  list-style: none;
}

.redemption-notice,
.redemption-list p {
  overflow-wrap: anywhere;
}

.point-mall-pagination {
  justify-content: flex-end;
}
</style>
