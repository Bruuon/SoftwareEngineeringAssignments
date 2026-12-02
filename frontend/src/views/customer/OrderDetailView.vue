<template>
  <div class="page">
    <div class="header">
      <div>
        <h1>订单详情</h1>
        <p>{{ order?.orderNo || '查看订单明细' }}</p>
      </div>
      <div class="header-actions">
        <el-button v-if="canCancel" type="danger" plain :disabled="cancelling" @click="handleCancel">取消订单</el-button>
        <el-button @click="goList">返回订单列表</el-button>
      </div>
    </div>

    <div v-if="cancelError" class="state error">{{ cancelError }}</div>

    <div v-if="loading" class="state">加载中</div>
    <div v-else-if="errorMessage" class="state error">{{ errorMessage }}</div>

    <div v-else-if="order" class="content">
      <el-card>
        <h2>订单信息</h2>
        <div class="info-grid">
          <span>订单号</span>
          <strong>{{ order.orderNo }}</strong>
          <span>店铺</span>
          <strong>{{ order.shopName }}</strong>
          <span>状态</span>
          <strong>{{ statusText(order) }}</strong>
          <span>创建时间</span>
          <strong>{{ order.createdAt }}</strong>
          <span>备注</span>
          <strong>{{ order.remark || '无' }}</strong>
        </div>
      </el-card>

      <el-card>
        <h2>收货地址</h2>
        <p class="address">
          {{ order.consignee }} {{ order.phone }}
          {{ order.region }} {{ order.addressDetail }}
        </p>
      </el-card>

      <el-card>
        <h2>商品明细</h2>
        <div v-for="item in order.details || []" :key="item.id" class="item-row">
          <div>
            <strong>{{ item.itemName }}</strong>
            <p v-if="item.dishFlavor" class="meta">{{ item.dishFlavor }}</p>
          </div>
          <span>￥{{ formatMoney(item.unitPrice) }}</span>
          <span>×{{ item.quantity }}</span>
          <span>￥{{ formatMoney(item.amount) }}</span>
        </div>
      </el-card>

      <el-card class="amount-card">
        <div class="amount-row">
          <span>商品金额</span>
          <strong>￥{{ formatMoney(order.amount) }}</strong>
        </div>
        <div class="amount-row">
          <span>优惠金额</span>
          <strong>￥{{ formatMoney(order.discountAmount) }}</strong>
        </div>
        <div class="amount-row">
          <span>配送费</span>
          <strong>￥{{ formatMoney(order.deliveryFee) }}</strong>
        </div>
        <span>{{ order.paymentMethod === 2 ? '钱包支付' : '第三方直接支付' }}</span>
            <el-button v-if="order.status === 3" :disabled="confirming" @click="receive(order.id)">确认收货</el-button>
        <div class="amount-row payable">
          <span>实付金额</span>
          <strong>￥{{ formatMoney(order.payableAmount ?? order.amount) }}</strong>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { confirmOrder, cancelOrder, getOrderDetail } from '../../api/order'
import { getOrderStatusText } from '../../utils/orderStatus'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const errorMessage = ref('')
const order = ref(null)
const cancelling = ref(false)
const cancelError = ref('')

// 与后端一致：只有待派送（2）可取消
const canCancel = computed(() => order.value?.status === 2)

const handleCancel = async () => {
  try {
    await ElMessageBox.confirm('库存与红包会退回，确定取消这笔订单吗？', '取消订单', {
      confirmButtonText: '确定取消',
      cancelButtonText: '再想想',
      type: 'warning',
    })
  } catch {
    return // 用户点了"再想想"或关闭了弹窗
  }
  cancelError.value = ''
  cancelling.value = true
  try {
    await cancelOrder(Number(route.params.id), null)
    ElMessage.success('订单已取消')
    await loadOrder()
  } catch (error) {
    cancelError.value = error?.message || '取消失败'
  } finally {
    cancelling.value = false
  }
}

const loadOrder = async () => {
  loading.value = true
  errorMessage.value = ''
  try {
    order.value = await getOrderDetail(Number(route.params.id))
  } catch (error) {
    errorMessage.value = error?.message || '订单详情加载失败'
    order.value = null
  } finally {
    loading.value = false
  }
}

const goList = () => {
  router.push('/customer/orders')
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
    await loadOrder()
  } catch (error) {
    ElMessage.error(error.message || '确认收货失败')
  } finally {
    confirming.value = false
  }
}

onMounted(loadOrder)
</script>

<style scoped>
.page {
  min-height: 100%;
}
.header,
.content {
  margin: 0 0 22px;
}
.header {
  display: flex;
  justify-content: space-between;
  gap: 16px;
}

.header-actions {
  display: flex;
  gap: 8px;
}
.header h1 {
  margin: 0;
  font-size: 24px;
}
.header p {
  margin: 8px 0 0;
  color: var(--app-muted);
}
.content {
  display: grid;
  gap: 16px;
}
h2 {
  margin: 0 0 16px;
  font-size: 18px;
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
.info-grid {
  display: grid;
  grid-template-columns: 120px 1fr;
  gap: 12px;
}
.info-grid span,
.meta {
  color: var(--app-muted);
}
.address {
  margin: 0;
  color: #303133;
}
.item-row {
  display: grid;
  grid-template-columns: 1fr 90px 60px 90px;
  gap: 10px;
  padding: 12px 0;
  border-top: 1px solid #ebeef5;
  align-items: center;
}
.meta {
  margin: 6px 0 0;
  font-size: 13px;
}
.amount-card {
  max-width: 420px;
  justify-self: end;
  width: 100%;
}
.amount-row {
  display: flex;
  justify-content: space-between;
  padding: 8px 0;
}
.payable strong {
  color: #e07900;
  font-size: 20px;
}
@media (max-width: 760px) {
  .header {
    display: block;
  }
  .item-row,
  .info-grid {
    grid-template-columns: 1fr;
  }
  .amount-card {
    justify-self: stretch;
  }
}
</style>
