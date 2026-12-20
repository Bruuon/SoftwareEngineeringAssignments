<template>
  <div class="workspace-page">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Platform admin</p>
        <h1>退款申诉</h1>
      </div>
    </header>

    <el-tabs v-model="tab" @tab-change="reloadFirstPage">
      <el-tab-pane label="待裁决" name="pending" />
      <el-tab-pane label="已裁决" name="resolved" />
    </el-tabs>

    <form class="toolbar" @submit.prevent="reloadFirstPage">
      <div class="left">
        <el-input v-model="orderNo" placeholder="请输入订单号" aria-label="订单号" class="search-input" clearable @clear="reloadFirstPage" />
        <el-select v-model="shopId" placeholder="全部店铺" aria-label="店铺" class="shop-select" clearable @change="reloadFirstPage">
          <el-option v-for="shop in shops" :key="shop.id" :label="shop.shopName" :value="shop.id" />
        </el-select>
        <el-button native-type="submit" type="primary">查询</el-button>
      </div>
    </form>

    <p v-if="error" role="alert" class="queue-error">{{ error }}</p>
    <WorkspaceTable :data="rows" v-loading="loading">
      <el-table-column prop="orderNo" label="订单号" min-width="195" />
      <el-table-column prop="shopName" label="店铺" min-width="150" />
      <el-table-column label="申请金额" width="130">
        <template #default="{ row }">{{ refundMoney(row.amount) }}</template>
      </el-table-column>
      <el-table-column label="售后状态" min-width="175">
        <template #default="{ row }"><RefundStatusTag :status="row.refundStatus" /></template>
      </el-table-column>
      <el-table-column label="平台受理时间" width="176">
        <template #default="{ row }">{{ refundTime(row.platformReceivedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="100">
        <template #default="{ row }">
          <RouterLink
            class="refund-case-link"
            :to="{ name: 'platform-refund', params: { id: row.orderId }, query: refundListQuery }"
          >
            {{ row.refundStatus === 'PLATFORM_PENDING' ? '处理申诉' : '查看结果' }}
          </RouterLink>
        </template>
      </el-table-column>
    </WorkspaceTable>

    <el-pagination
      v-if="total > pageSize"
      layout="total, prev, pager, next"
      :total="total"
      :current-page="page"
      :page-size="pageSize"
      @current-change="changePage"
    />
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import WorkspaceTable from '../../components/ui/WorkspaceTable.vue'
import RefundStatusTag from '../../components/refund/RefundStatusTag.vue'
import { getPlatformRefunds } from '../../api/refund'
import { refundMoney, refundTime } from '../../utils/refund'
import request from '../../utils/request'

const query = useRoute().query
const tab = ref(query.tab === 'resolved' ? 'resolved' : 'pending')
const orderNo = ref(typeof query.orderNo === 'string' ? query.orderNo : '')
const shopId = ref(Number(query.shopId) || null)
const rows = ref([])
const shops = ref([])
const loading = ref(false)
const error = ref('')
const page = ref(Math.max(1, Number.parseInt(query.page, 10) || 1))
const pageSize = 15
const total = ref(0)
let latestRequest = 0
const refundListQuery = computed(() => ({
  tab: tab.value,
  shopId: shopId.value || undefined,
  orderNo: orderNo.value.trim() || undefined,
  page: page.value > 1 ? page.value : undefined,
}))

async function load() {
  const version = ++latestRequest
  error.value = ''
  loading.value = true
  try {
    const result = await getPlatformRefunds({
      page: page.value,
      pageSize,
      pending: tab.value === 'pending',
      orderNo: orderNo.value.trim() || undefined,
      shopId: shopId.value || undefined,
    })
    if (version !== latestRequest) return
    rows.value = result.records || []
    total.value = result.total || 0
    if (!rows.value.length && page.value > 1) return changePage(Math.max(1, Math.ceil(total.value / pageSize)))
  } catch (failure) {
    if (version === latestRequest) error.value = failure.message || '退款申诉加载失败'
  } finally {
    if (version === latestRequest) loading.value = false
  }
}

function changePage(value) {
  page.value = value
  return load()
}

function reloadFirstPage() {
  return changePage(1)
}

onMounted(async () => {
  load()
  try {
    shops.value = await request.get('/admin/shops')
  } catch {
    shops.value = []
  }
})
</script>

<style src="../../assets/workspace-pages.css"></style>
<style scoped>
.el-pagination { margin-top: 16px; }
.queue-error { color: var(--status-clay); }
.refund-case-link {
  display: inline-flex;
  align-items: center;
  min-height: 36px;
  font-weight: 600;
  text-underline-offset: 3px;
}
</style>
