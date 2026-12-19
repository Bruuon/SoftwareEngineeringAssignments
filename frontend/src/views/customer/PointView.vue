<template>
  <section class="panel point-view" aria-label="我的积分" :aria-busy="loading">
    <header class="section-head">
      <h2>积分明细</h2>
      <div v-if="balance !== null" aria-label="可用积分" class="point-balance">
        <span class="meta">可用积分</span>
        <strong class="numeric">{{ balance }}</strong>
      </div>
    </header>

    <div class="point-sign-in">
      <button type="button" class="action" :disabled="loading || signing || !signInStatus?.available || signInStatus?.signedIn" @click="submitSignIn">
        {{ signInStatus?.signedIn ? '今日已签到' : '每日签到' }}
      </button>
      <span v-if="signInNotice" role="status">{{ signInNotice }}</span>
      <span v-if="signInError" class="error" role="alert">{{ signInError }}</span>
    </div>

    <p v-if="loading" class="state" role="status">正在读取积分明细…</p>
    <div v-else-if="error" class="point-error">
      <p class="error" role="alert">{{ error }}</p>
      <button type="button" class="action" @click="load(requestedPage)">重试</button>
    </div>
    <p v-else-if="!records.length" class="state">暂无积分明细</p>

    <template v-else>
      <div class="point-table">
        <table aria-label="积分变动记录">
          <thead>
            <tr>
              <th scope="col">时间</th>
              <th scope="col">类型</th>
              <th scope="col">积分变动</th>
              <th scope="col">变动后余额</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in records" :key="item.txNo">
              <td class="numeric">{{ formatTime(item.createdAt) }}</td>
              <td>{{ item.sourceType === 'SIGN_IN' && item.txType === 'EARN' ? '签到奖励' : item.txType === 'SPEND' && item.sourceType === 'MALL' ? '商城兑换' : (transactionTypes[item.txType]?.label ?? item.txType) }}</td>
              <td class="numeric">{{ transactionTypes[item.txType]?.sign ?? '' }}{{ item.points }}</td>
              <td class="numeric">{{ item.balanceAfter }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <nav v-if="pageCount > 1" aria-label="积分明细分页" class="point-pagination">
        <button type="button" class="action" :disabled="page === 1" @click="load(page - 1)">
          上一页
        </button>
        <span class="meta" aria-live="polite">第 {{ page }} / {{ pageCount }} 页</span>
        <button type="button" class="action" :disabled="page >= pageCount" @click="load(page + 1)">
          下一页
        </button>
      </nav>
    </template>
  </section>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { getPointBalance, getPointTransactions, getPointSignIn, signInForPoints } from '../../api/points'

const PAGE_SIZE = 10
const transactionTypes = {
  EARN: { label: '获取积分', sign: '+' },
  SPEND: { label: '订单抵扣', sign: '-' },
  REFUND: { label: '退回积分', sign: '+' },
  EXPIRE: { label: '积分过期', sign: '-' },
  ADJUST: { label: '积分调整', sign: '' },
}

const balance = ref(null)
const records = ref([])
const page = ref(1)
const total = ref(0)
const requestedPage = ref(1)
const loading = ref(false)
const error = ref('')
const pageCount = computed(() => Math.ceil(total.value / PAGE_SIZE))

async function load(nextPage) {
  if (loading.value) return

  requestedPage.value = nextPage
  loading.value = true
  error.value = ''
  try {
    const [account, transactions] = await Promise.all([
      getPointBalance(),
      getPointTransactions({ page: nextPage, pageSize: PAGE_SIZE }),
    ])
    balance.value = account.availablePoints
    records.value = transactions.records
    page.value = transactions.page
    total.value = transactions.total
  } catch (failure) {
    error.value = failure?.message || '积分明细加载失败'
  } finally {
    loading.value = false
  }
}

const formatTime = (value) => value?.replace('T', ' ').slice(0, 19) || '—'

const signInStatus = ref(null)
const signing = ref(false)
const signInError = ref('')
const signInNotice = ref('')

async function loadSignIn() {
  try {
    signInStatus.value = await getPointSignIn()
  } catch (failure) {
    signInError.value = failure?.message || '签到状态读取失败'
  }
}

async function submitSignIn() {
  if (signing.value || loading.value || !signInStatus.value?.available || signInStatus.value.signedIn) return

  signing.value = true
  signInError.value = ''
  try {
    signInStatus.value = await signInForPoints()
    signInNotice.value = `获得 ${signInStatus.value.points} 积分`
    await load(1)
  } catch (failure) {
    signInError.value = failure?.message || '签到失败，请重试'
  } finally {
    signing.value = false
  }
}

onMounted(() => {
  load(1)
  loadSignIn()
})
</script>

<style scoped>
.point-view {
  display: grid;
  gap: 18px;
  padding: 24px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
}

.point-view .section-head,
.point-balance,
.point-sign-in,
.point-pagination,
.point-error {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}

.point-view .section-head {
  justify-content: space-between;
}

.point-view .section-head h2 {
  margin: 0;
  color: var(--ink-primary);
  font-size: 18px;
  font-weight: 700;
}

.point-balance {
  padding: 8px 16px;
  border-radius: var(--radius-pill);
  background: var(--accent-amber-soft);
}

.point-balance .meta {
  color: var(--ink-secondary);
  font-size: 13px;
  font-weight: 600;
}

.point-balance strong {
  color: var(--ink-primary);
  font-size: 22px;
  font-weight: 700;
}

.point-sign-in {
  padding: 14px 16px;
  border-radius: var(--radius-control);
  background: var(--bg-canvas);
  border: 1px solid var(--border-hairline);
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
    border-color 180ms var(--ease-out),
    transform 180ms var(--spring);
}

.point-sign-in .action:not(:disabled) {
  border-color: var(--accent-amber);
  background: var(--accent-amber);
  color: var(--on-amber);
}

.point-sign-in .action:not(:disabled):hover {
  border-color: var(--accent-amber-hover);
  background: var(--accent-amber-hover);
}

.action:not(:disabled):hover {
  border-color: var(--ink-primary);
  background: var(--bg-subtle);
}

.action:disabled {
  background: var(--bg-subtle);
  border-color: var(--border-hairline);
  color: var(--ink-muted);
}

.point-sign-in span[role='status'] {
  color: var(--status-sage);
  font-size: 13px;
  font-weight: 600;
}

.error {
  margin: 0;
  color: var(--status-clay);
  font-size: 13px;
  font-weight: 600;
}

.state {
  margin: 0;
  padding: 28px 16px;
  border-radius: var(--radius-control);
  background: var(--bg-canvas);
  color: var(--ink-muted);
  font-size: 14px;
  text-align: center;
}

.point-table {
  overflow-x: auto;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-control);
}

table {
  border-collapse: collapse;
  width: 100%;
  text-align: left;
}

th,
td {
  padding: 13px 14px;
  border-bottom: 1px solid var(--border-hairline);
  white-space: nowrap;
}

th {
  background: var(--bg-canvas);
  color: var(--ink-muted);
  font-size: 13px;
  font-weight: 400;
}

td {
  color: var(--ink-secondary);
  font-size: 14px;
}

tbody tr:hover td {
  background: var(--bg-canvas);
}

tbody tr:last-child td {
  border-bottom: 0;
}

.point-pagination {
  justify-content: flex-end;
}

.point-pagination .meta {
  color: var(--ink-muted);
  font-size: 13px;
}
</style>
