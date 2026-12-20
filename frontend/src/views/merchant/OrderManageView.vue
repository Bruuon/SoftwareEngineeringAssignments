<template>
  <div class="workspace-page">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Merchant studio</p>
        <h1>订单明细</h1>
      </div>
    </header>
    <div class="toolbar">
      <div class="left">
        <el-select
          v-model="shopId"
          placeholder="请选择店铺"
          class="shop-select"
          @change="reloadFirstPage"
        >
          <el-option v-for="s in shops" :key="s.id" :label="s.shopName" :value="s.id" />
        </el-select>
        <el-input
          v-model="keyword"
          placeholder="请输入订单号"
          class="search-input"
          clearable
          @keyup.enter="reloadFirstPage"
          @clear="reloadFirstPage"
        >
          <template #prefix>
            <AppIcon name="search" :size="16" />
          </template>
        </el-input>
        <el-select
          v-model="statusFilter"
          placeholder="全部状态"
          class="type-select"
          @change="reloadFirstPage"
        >
          <el-option label="全部状态" :value="null" />
          <el-option label="待付款" :value="1" />
          <el-option label="待派送" :value="2" />
          <el-option label="已派送" :value="3" />
          <el-option label="已完成" :value="4" />
          <el-option label="已取消" :value="5" />
        </el-select>
        <el-button :type="pendingOnly ? 'danger' : ''" :aria-pressed="pendingOnly" @click="togglePending">
          待处理退款
        </el-button>
      </div>
    </div>

    <WorkspaceTable :data="orders" v-loading="loading">
      <el-table-column prop="orderNo" label="订单号" min-width="240">
        <template #default="{ row }">
          <div class="order-reference">
            <span>{{ row.orderNo }}</span>
            <MomentsCopyButton v-if="row.orderNo" :text="row.orderNo" />
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="consignee" label="顾客" width="120" />
      <el-table-column label="实付金额" width="120">
        <template #default="{ row }">{{ refundMoney(row.payableAmount ?? row.amount) }}</template>
      </el-table-column>
      <el-table-column label="状态" min-width="230">
        <template #default="{ row }">
          <div class="merchant-order-status">
            <el-tag :type="getOrderStatusTagType(row.status)">{{ getOrderStatusText(row.status) }}</el-tag>
            <RefundStatusTag :status="row.refundStatus" />
          </div>
        </template>
      </el-table-column>
      <el-table-column label="下单时间" width="180">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" min-width="180">
        <template #default="{ row }">
          <el-button link type="primary" v-if="row.status === 2" @click="handleDispatch(row)"
            >派送</el-button
          >
          <el-button link type="success" v-if="row.status === 3 && row.refundStatus !== 'REFUNDED'" @click="handleComplete(row)"
            >完成</el-button
          >
          <RouterLink
            v-if="row.refundStatus"
            class="merchant-refund-link"
            :to="{ name: 'merchant-refund', params: { id: row.id }, query: refundListQuery }"
          >
            {{ refundAction(row.refundStatus) }}
          </RouterLink>
          <span v-if="!row.refundStatus && row.status !== 2 && row.status !== 3" class="hint">不可操作</span>
        </template>
      </el-table-column>
    </WorkspaceTable>
    <el-pagination
      v-if="total > pageSize"
      :current-page="page"
      :page-size="pageSize"
      :total="total"
      layout="total, prev, pager, next"
      @current-change="changePage"
    />
  </div>
</template>

<script setup>
import WorkspaceTable from '@/components/ui/WorkspaceTable.vue'
import MomentsCopyButton from '@/components/moments/MomentsCopyButton.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import RefundStatusTag from '@/components/refund/RefundStatusTag.vue'
import { computed, ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import { getMerchantShopList } from '@/api/shop'
import { getOrderStatusTagType, getOrderStatusText } from '@/utils/orderStatus'
import { refundMoney } from '@/utils/refund'

const query = useRoute().query
const shops = ref([])
const shopId = ref(null)
const keyword = ref(typeof query.orderNo === 'string' ? query.orderNo : '')
const statusFilter = ref([1, 2, 3, 4, 5].includes(Number(query.status)) ? Number(query.status) : null)
const orders = ref([])
const loading = ref(false)
const pendingOnly = ref(query.pending === '1')
const page = ref(Math.max(1, Number.parseInt(query.page, 10) || 1))
const total = ref(0)
const pageSize = 20
let latestRequest = 0
const refundListQuery = computed(() => ({
  shopId: shopId.value,
  status: statusFilter.value ?? undefined,
  orderNo: keyword.value.trim() || undefined,
  pending: pendingOnly.value ? '1' : undefined,
  page: page.value > 1 ? page.value : undefined,
}))

const formatTime = (value) => String(value || '').replace('T', ' ').slice(0, 19)

const loadShops = async () => {
  try {
    const res = await getMerchantShopList()
    shops.value = Array.isArray(res) ? res : res?.records || []
    if (shops.value.length > 0) {
      const preferred =
        shops.value.find((shop) => String(shop.id) === query.shopId) ||
        shops.value.find((shop) => shop.businessStatus === 1) ||
        shops.value[0]
      shopId.value = preferred.id
      loadOrders()
    }
  } catch (e) {
    ElMessage.error(e.message || '加载店铺失败')
  }
}

const loadOrders = async () => {
  if (!shopId.value) {
    return
  }
  const version = ++latestRequest
  loading.value = true
  try {
    const result = await request.get(`/merchant/shops/${shopId.value}/orders`, {
      params: {
        status: statusFilter.value,
        orderNo: keyword.value.trim() || undefined,
        refundStatus: pendingOnly.value ? 'MERCHANT_PENDING' : undefined,
        page: page.value,
        pageSize,
      },
    })
    if (version !== latestRequest) return
    orders.value = result.records || []
    total.value = result.total || 0
    if (!orders.value.length && page.value > 1) {
      page.value = Math.max(1, Math.ceil(total.value / pageSize))
      return loadOrders()
    }
  } catch (e) {
    if (version === latestRequest) ElMessage.error(e.message || '加载失败')
  } finally {
    if (version === latestRequest) loading.value = false
  }
}

function changePage(value) {
  page.value = value
  return loadOrders()
}

function reloadFirstPage() {
  return changePage(1)
}

function togglePending() {
  pendingOnly.value = !pendingOnly.value
  return reloadFirstPage()
}

function refundAction(status) {
  if (status === 'MERCHANT_PENDING') return '处理退款'
  return status === 'REFUNDED' ? '查看退款记录' : '查看退款进度'
}

async function updateOrder(row, action, message) {
  try {
    await request.post(`/merchant/orders/${row.id}/${action}`)
    ElMessage.success(message)
  } catch (error) {
    ElMessage.error(error.message || '订单操作失败')
  }
  await loadOrders()
}

const handleDispatch = (row) => updateOrder(row, 'dispatch', '已派送')
const handleComplete = (row) => updateOrder(row, 'complete', '已完成')

onMounted(loadShops)
</script>

<style src="../../assets/workspace-pages.css"></style>

<style scoped>
.merchant-order-status {
  display: inline-flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
}
.el-pagination { margin-top: 16px; }

.merchant-refund-link {
  display: inline-flex;
  align-items: center;
  min-height: 36px;
  margin-inline: 6px;
  color: var(--status-clay);
  font-weight: 600;
  text-decoration: none;
}

.merchant-refund-link:hover { text-decoration: underline; }

.order-reference {
  display: flex;
  align-items: center;
  gap: 8px;
  overflow-wrap: anywhere;
}
</style>
