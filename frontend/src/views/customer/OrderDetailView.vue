<template>
  <div class="customer-page">
    <div class="header">
      <div>
        <span class="eyebrow">ORDER DETAILS</span>
        <h1>订单详情</h1>
      </div>
      <div class="header-actions">
        <MomentsHoldButton v-if="canCancel" :disabled="cancelling" @confirm="handleCancel">
          取消订单
        </MomentsHoldButton>
        <button type="button" class="action" @click="goList">
          <AppIcon name="arrow-left" :size="15" /> 返回订单列表
        </button>
      </div>
    </div>

    <p v-if="cancelError" class="state error" role="alert">{{ cancelError }}</p>
    <p v-if="loading" class="state">加载中</p>
    <p v-else-if="errorMessage" class="state error">{{ errorMessage }}</p>

    <div v-else-if="order" class="detail">
      <div class="information">
        <section class="panel">
          <div class="section-head">
            <h2>{{ order.shopName }}</h2>
            <div class="order-status">
              <span class="pill-tag" :data-status="order.status">{{ statusText(order) }}</span>
              <RefundStatusTag :status="order.refundStatus" />
            </div>
          </div>
          <dl class="facts">
            <dt>订单号</dt>
            <dd class="order-no numeric">
              {{ order.orderNo }}
              <MomentsCopyButton v-if="order.orderNo" :text="order.orderNo" />
            </dd>
            <dt>创建时间</dt>
            <dd class="numeric">{{ order.createdAt }}</dd>
            <dt>备注</dt>
            <dd>{{ order.remark || '无' }}</dd>
          </dl>
        </section>

        <section class="panel">
          <div class="section-head">
            <h2>收货地址</h2>
            <AppIcon name="map-pin" :size="18" />
          </div>
          <strong>{{ order.consignee }}</strong> <span class="meta">{{ order.phone }}</span>
          <p class="address">{{ order.region }} {{ order.addressDetail }}</p>
        </section>

        <section class="panel">
          <h2>商品明细</h2>
          <div v-for="item in order.details || []" :key="item.id" class="line-item">
            <div>
              <strong>{{ item.itemName }}</strong>
              <p class="meta">
                ￥{{ formatMoney(item.unitPrice)
                }}<template v-if="item.dishFlavor"> · {{ item.dishFlavor }}</template>
              </p>
            </div>
            <span class="meta">×{{ item.quantity }}</span>
            <strong class="numeric">￥{{ formatMoney(item.amount) }}</strong>
          </div>
        </section>
      </div>

      <aside class="panel receipt">
        <h2>支付明细</h2>
        <div class="bill-row">
          <span>商品金额</span><span>￥{{ formatMoney(order.amount) }}</span>
        </div>
        <div class="bill-row">
          <span>优惠金额</span><span>￥{{ formatMoney(order.discountAmount) }}</span>
        </div>
        <div class="bill-row">
          <span>配送费</span><span>￥{{ formatMoney(order.deliveryFee) }}</span>
        </div>
        <div class="bill-row">
          <span>支付方式</span
          ><span>{{ order.paymentMethod === 2 ? '钱包支付' : '第三方模拟支付' }}</span>
        </div>
        <div class="bill-row bill-total">
          <span>实付金额</span
          ><strong>￥{{ formatMoney(order.payableAmount ?? order.amount) }}</strong>
        </div>
        <button
          v-if="order.status === 3 && order.refundStatus !== 'REFUNDED'"
          type="button"
          class="action primary receive"
          :disabled="confirming"
          @click="receive(order.id)"
        >
          确认收货
        </button>
        <button
          v-if="order.canApplyRefund || order.refundStatus"
          type="button"
          class="action receive"
          @click="refundOpen = true"
        >{{ order.refundStatus ? '查看退款进度' : '申请退款' }}</button>
      </aside>
    </div>
    <CustomerRefundDrawer v-if="order && refundOpen" v-model="refundOpen" :order="order" @changed="refundChanged" />
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { confirmOrder, cancelOrder, getOrderDetail } from '../../api/order'
import { getOrderStatusText } from '../../utils/orderStatus'

import AppIcon from '../../components/ui/AppIcon.vue'
import MomentsCopyButton from '../../components/moments/MomentsCopyButton.vue'
import MomentsHoldButton from '../../components/moments/MomentsHoldButton.vue'
import CustomerRefundDrawer from '../../components/refund/CustomerRefundDrawer.vue'
import RefundStatusTag from '../../components/refund/RefundStatusTag.vue'
import { refundMoney } from '../../utils/refund'
import './customer.css'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const errorMessage = ref('')
const order = ref(null)
const cancelling = ref(false)
const cancelError = ref('')
const refundOpen = ref(false)

// 与后端一致：只有待派送（2）可取消
const canCancel = computed(() => order.value?.status === 2)

const handleCancel = async () => {
  const current = order.value
  const notes = ['确定取消这笔订单吗？']
  if (current.paymentMethod === 2 && Number(current.payableAmount) > 0) {
    notes.push(`实付 ${refundMoney(current.payableAmount)} 将退回原付款钱包。`)
  } else if (current.paymentMethod === 1 && current.paidAt) {
    notes.push('本单使用模拟支付，取消后结束该笔模拟交易。')
  }
  if (current.couponCode) notes.push('红包按原有效期退回。')
  try {
    await ElMessageBox.confirm(notes.join(''), '取消订单', {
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

function refundChanged(status) {
  order.value = { ...order.value, canApplyRefund: false, refundStatus: status }
}

const confirming = ref(false)

async function receive(id) {
  if (confirming.value) {
    return
  }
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
.header-actions,
.order-no {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.detail,
.information {
  display: grid;
  align-items: start;
  gap: 20px;
}

.detail {
  grid-template-columns: minmax(0, 1.5fr) minmax(260px, 1fr);
}

.facts {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 12px 16px;
  margin: 0;
  font-size: 14px;
}

.facts dt {
  align-self: center;
  color: var(--ink-muted);
}

.facts dd {
  margin: 0;
  overflow-wrap: anywhere;
}

.address {
  margin-top: 6px;
  color: var(--ink-secondary);
}

.receipt {
  position: sticky;
  top: 86px;
}

.receive {
  width: 100%;
  margin-top: 16px;
}

@media (max-width: 760px) {
  .detail {
    grid-template-columns: minmax(0, 1fr);
  }

  .receipt {
    position: static;
  }
}
</style>
