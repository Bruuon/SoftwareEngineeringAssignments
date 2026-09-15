<template>
  <div class="page">
    <div class="header">
      <div>
        <h1>订单详情</h1>
        <p>{{ order?.orderNo || '查看订单明细' }}</p>
      </div>
      <el-button @click="goList">返回订单列表</el-button>
    </div>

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
        <div class="amount-row payable">
          <span>实付金额</span>
          <strong>￥{{ formatMoney(order.payableAmount ?? order.amount) }}</strong>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getOrderDetail } from '../../api/order'
import { getOrderStatusText } from '../../utils/orderStatus'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const errorMessage = ref('')
const order = ref(null)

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

onMounted(loadOrder)
</script>

<style scoped>
.page {
  min-height: 100vh;
  background: #f6f7f9;
  padding: 24px;
}
.header,
.content {
  max-width: 1200px;
  margin: 0 auto 24px;
}
.header {
  display: flex;
  justify-content: space-between;
  gap: 16px;
}
.header h1 {
  margin: 0;
  font-size: 22px;
}
.header p {
  margin: 8px 0 0;
  color: #606266;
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
  max-width: 1200px;
  margin: 0 auto;
  padding: 24px;
  text-align: center;
  color: #606266;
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
  color: #606266;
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
  color: #f56c6c;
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
