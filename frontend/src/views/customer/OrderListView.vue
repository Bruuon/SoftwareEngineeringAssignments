<template>
  <div class="customer-page">
    <div class="header">
      <div>
        <span class="eyebrow">ORDER HISTORY</span>
        <h1>我的订单</h1>
      </div>
      <button type="button" class="action" @click="$router.back()">
        <AppIcon name="arrow-left" :size="15" /> 返回
      </button>
    </div>
    <MomentsLeafTabs
      v-model="activeStatus"
      class="order-filters"
      :options="statusOptions"
      aria-label="订单状态"
      @change="loadOrders"
    />
    <div v-if="loading" class="state">加载中</div>
    <div v-else-if="errorMessage" class="state error">{{ errorMessage }}</div>
    <el-empty v-else-if="orders.length === 0" description="暂无订单">
      <template #image><AppIcon name="orders" :size="30" /></template>
    </el-empty>
    <div v-else class="order-list">
      <article v-for="order in orders" :key="order.id" class="panel order-card">
        <div class="order-main">
          <div class="title-row">
            <h2>{{ order.shopName }}</h2>
            <div class="order-status">
              <span class="pill-tag" :data-status="order.status">{{ statusText(order) }}</span>
              <RefundStatusTag :status="order.refundStatus" />
            </div>
          </div>
          <p class="meta">收货人 {{ order.consignee }} · {{ formatTime(order.createdAt) }}</p>
          <div class="order-no meta">
            {{ order.orderNo }}
            <MomentsCopyButton v-if="order.orderNo" :text="order.orderNo" />
          </div>
        </div>
        <div class="order-side">
          <strong class="numeric">￥{{ formatMoney(order.payableAmount ?? order.amount) }}</strong>
          <span class="meta">{{ order.paymentMethod === 2 ? '钱包支付' : '第三方模拟支付' }}</span>
          <div class="order-actions">
            <button
              v-if="order.status === 3 && order.refundStatus !== 'REFUNDED'"
              type="button"
              class="action primary"
              :disabled="confirming"
              @click="receive(order.id)"
            >
              确认收货
            </button>
            <button type="button" class="action" @click="goDetail(order.id)">详情</button>
          </div>
        </div>
      </article>
    </div>
  </div>
</template>

<script setup>
import { ElMessage } from 'element-plus'
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { confirmOrder, getOrders } from '../../api/order'
import { getOrderStatusText } from '../../utils/orderStatus'

import AppIcon from '../../components/ui/AppIcon.vue'
import MomentsCopyButton from '../../components/moments/MomentsCopyButton.vue'
import MomentsLeafTabs from '../../components/moments/MomentsLeafTabs.vue'
import RefundStatusTag from '../../components/refund/RefundStatusTag.vue'
import './customer.css'

const activeStatus = ref('all')
const statusOptions = [
  { value: 'all', label: '全部' },
  ...[2, 3, 4, 5].map((value) => ({ value, label: getOrderStatusText(value) })),
  { value: 'refunded', label: '已退款' },
]
let latestRequest = 0

const router = useRouter()
const loading = ref(false)
const errorMessage = ref('')
const orders = ref([])

const loadOrders = async () => {
  const request = ++latestRequest
  loading.value = true
  errorMessage.value = ''
  try {
    const params = { page: 1, pageSize: 10 }
    if (activeStatus.value === 'refunded') {
      params.refundStatus = 'REFUNDED'
    } else if (activeStatus.value !== 'all') {
      params.status = activeStatus.value
    }
    const page = await getOrders(params)
    if (request !== latestRequest) {
      return
    }
    orders.value = page?.records || []
  } catch (error) {
    if (request !== latestRequest) {
      return
    }
    errorMessage.value = error?.message || '订单加载失败'
    orders.value = []
  } finally {
    if (request === latestRequest) {
      loading.value = false
    }
  }
}

const goDetail = (id) => {
  router.push(`/customer/orders/${id}`)
}

const formatMoney = (value) => Number(value || 0).toFixed(2)

const formatTime = (value) => String(value || '').replace('T', ' ').slice(0, 19)

const statusText = (order) => order.statusText || getOrderStatusText(order.status)

const confirming = ref(false)

async function receive(id) {
  if (confirming.value) {
    return
  }
  confirming.value = true
  try {
    await confirmOrder(id)
    ElMessage.success('已确认收货')
    await loadOrders()
  } catch (error) {
    ElMessage.error(error.message || '确认收货失败')
  } finally {
    confirming.value = false
  }
}

onMounted(loadOrders)
</script>

<style scoped>
.order-filters {
  max-width: 100%;
  margin-bottom: 20px;
}

.order-list,
.order-main,
.order-side {
  display: grid;
  gap: 8px;
}

.order-list {
  gap: 16px;
}

.order-card,
.title-row,
.order-no,
.order-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.order-card {
  justify-content: space-between;
}

.order-side {
  justify-items: end;
}

.order-side > strong {
  font-size: 20px;
}

@media (max-width: 620px) {
  .order-card {
    display: grid;
  }

  .order-side {
    justify-items: start;
  }
}
</style>
