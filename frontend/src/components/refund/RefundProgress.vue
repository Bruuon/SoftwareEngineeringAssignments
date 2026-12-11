<template>
  <div class="refund-progress">
    <div class="refund-overview">
      <div>
        <strong>{{ refund.order.shopName || '订单' }}</strong>
        <p class="refund-muted">{{ refund.order.orderNo }}</p>
      </div>
      <RefundStatusTag :status="refund.order.refundStatus" />
    </div>

    <dl class="refund-facts">
      <div><dt>订单状态</dt><dd>{{ getOrderStatusText(refund.order.orderStatus) }}</dd></div>
      <div><dt>退款金额</dt><dd>{{ refundMoney(refund.order.amount) }}</dd></div>
      <div><dt>退款去向</dt><dd>{{ refundDestination(refund.order.paymentMethod, refund.order.amount) }}</dd></div>
      <div v-if="refund.order.dispatchedAt"><dt>派送时间</dt><dd>{{ refundTime(refund.order.dispatchedAt) }}</dd></div>
      <div v-if="refund.order.completedAt"><dt>完成时间</dt><dd>{{ refundTime(refund.order.completedAt) }}</dd></div>
    </dl>

    <details v-if="refund.items?.length" class="refund-items">
      <summary>查看商品明细</summary>
      <ul>
        <li v-for="item in refund.items" :key="item.id">
          <span>{{ item.itemName }} ×{{ item.quantity }}</span>
          <span>{{ refundMoney(item.amount) }}</span>
        </li>
      </ul>
    </details>

    <p v-if="refund.order.refundStatus === 'MERCHANT_PENDING'" class="refund-muted">
      商家处理截止时间 {{ refundTime(refund.merchantDueAt) }}，逾期转平台处理。
    </p>
    <ol class="refund-timeline" aria-label="退款处理记录">
      <li v-for="entry in timeline" :key="entry.title">
        <div class="refund-event">
          <strong>{{ entry.title }}</strong>
          <time :datetime="entry.at">{{ refundTime(entry.at) }}</time>
        </div>
        <p v-if="entry.reason">{{ entry.reason }}</p>
      </li>
    </ol>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import RefundStatusTag from './RefundStatusTag.vue'
import { REFUND_REASONS, refundDestination, refundMoney, refundTime } from '../../utils/refund'
import { getOrderStatusText } from '../../utils/orderStatus'

const props = defineProps({ refund: { type: Object, required: true } })

const timeline = computed(() => {
  const record = props.refund
  let result
  if (record.refundedAt) {
    const notes = []
    if (record.order.paymentMethod === 1) notes.push('模拟退款完成')
    if (record.couponReturned === true) notes.push('原红包已退回')
    if (record.couponReturned === false) notes.push('原红包已过期')
    result = notes.join(' · ')
  }
  return [
    {
      title: REFUND_REASONS[record.category] || '申请退款',
      at: record.appliedAt,
      reason: record.customerReason,
    },
    {
      title: record.merchantApproved ? '商家同意退款' : '拒绝退款',
      at: record.merchantReviewedAt,
      reason: record.merchantReason,
    },
    {
      title: record.appealReason ? '顾客申请平台介入' : '商家处理逾期，系统转平台',
      at: record.platformReceivedAt,
      reason: record.appealReason,
    },
    {
      title: record.platformApproved ? '平台支持退款' : '平台驳回退款申请',
      at: record.platformReviewedAt,
      reason: record.platformReason,
    },
    { title: '已退款', at: record.refundedAt, reason: result },
    { title: '顾客撤回申请', at: record.withdrawnAt },
  ].filter((entry) => entry.at).reverse()
})
</script>

<style scoped>
.refund-progress { display: grid; gap: 1rem; }
.refund-overview, .refund-event {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
}
.refund-muted { margin: 0.25rem 0 0; color: #536275; }
.refund-facts { margin: 0; display: grid; gap: 0.5rem; }
.refund-facts div { display: flex; gap: 0.75rem; justify-content: space-between; }
.refund-facts dd { margin: 0; text-align: right; }
.refund-items summary { cursor: pointer; }
.refund-items ul { margin: 0.5rem 0; padding: 0; list-style: none; }
.refund-items li { display: flex; justify-content: space-between; gap: 0.75rem; padding-block: 0.25rem; }
.refund-timeline { margin: 0; padding: 0; list-style: none; }
.refund-timeline li { padding: 0.75rem 0; border-top: 1px solid #e4e7ec; }
.refund-timeline time { flex-shrink: 0; color: #536275; font-size: 0.78rem; }
.refund-timeline p { margin: 0.35rem 0 0; white-space: pre-wrap; overflow-wrap: anywhere; }
</style>
