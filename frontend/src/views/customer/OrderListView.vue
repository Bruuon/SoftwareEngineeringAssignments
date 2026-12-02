<template>
  <div class="page">
    <div class="header">
      <div>
        <h1>我的订单</h1>
        <p>查看历史订单和配送信息</p>
      </div>
      <el-button @click="$router.back()">返回</el-button>
    </div>

    <div v-if="loading" class="state">加载中</div>
    <div v-else-if="errorMessage" class="state error">{{ errorMessage }}</div>
    <el-empty v-else-if="orders.length === 0" description="暂无订单" />

    <div v-else class="order-list">
      <el-card v-for="order in orders" :key="order.id" class="order-card">
        <div class="order-main">
          <div>
            <div class="title-row">
              <strong>{{ order.orderNo }}</strong>
              <span class="status">{{ statusText(order) }}</span>
            </div>
            <p>{{ order.shopName }}</p>
            <p class="meta">收货人：{{ order.consignee }}</p>
            <p class="meta">创建时间：{{ order.createdAt }}</p>
          </div>
          <div class="order-side">
            <span>{{ order.paymentMethod === 2 ? '钱包支付' : '第三方直接支付' }}</span>
            <el-button v-if="order.status === 3" :disabled="confirming" @click="receive(order.id)">确认收货</el-button>
            <strong>￥{{ formatMoney(order.payableAmount ?? order.amount) }}</strong>
            <el-button type="primary" @click="goDetail(order.id)">详情</el-button>
          </div>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { ElMessage } from 'element-plus'
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { confirmOrder, getOrders } from '../../api/order'
import { getOrderStatusText } from '../../utils/orderStatus'

const router = useRouter()
const loading = ref(false)
const errorMessage = ref('')
const orders = ref([])

const loadOrders = async () => {
  loading.value = true
  errorMessage.value = ''
  try {
    const page = await getOrders({ page: 1, pageSize: 10 })
    orders.value = page?.records || []
  } catch (error) {
    errorMessage.value = error?.message || '订单加载失败'
    orders.value = []
  } finally {
    loading.value = false
  }
}

const goDetail = (id) => {
  router.push(`/customer/orders/${id}`)
}

const formatMoney = (value) => Number(value || 0).toFixed(2)

const statusText = (order) => order.statusText || getOrderStatusText(order.status)

const confirming = ref(false)

async function receive(id) {
  if (confirming.value) return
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
.page {
  min-height: 100%;
}
.header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin: 0 0 22px;
}
.header h1 {
  margin: 0;
  font-size: 24px;
}
.header p {
  margin: 8px 0 0;
  color: var(--app-muted);
}
.state {
  padding: 34px;
  text-align: center;
  color: var(--app-muted);
  background: #fff;
  border-radius: var(--app-radius);
}
.error {
  color: #f56c6c;
}
.order-list {
  display: grid;
  gap: 16px;
}
.order-main {
  display: flex;
  justify-content: space-between;
  gap: 16px;
}
.title-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.status {
  display: inline-flex;
  padding: 2px 9px;
  border-radius: 999px;
  background: #fff3cf;
  color: #c47a00;
  font-size: 12px;
  font-weight: 700;
}
.meta,
.order-main p {
  color: var(--app-muted);
}
.order-side {
  display: grid;
  gap: 12px;
  justify-items: end;
  align-content: center;
}
.order-side strong {
  color: #e07900;
  font-size: 20px;
}
@media (max-width: 700px) {
  .header {
    display: block;
  }
  .order-main {
    display: block;
  }
  .order-side {
    justify-items: start;
    margin-top: 12px;
  }
}
</style>
