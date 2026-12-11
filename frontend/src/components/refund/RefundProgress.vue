<template>
  <section class="refund-panel" aria-labelledby="refund-history-title">
    <header class="panel-heading">
      <h2 id="refund-history-title">处理记录</h2>
    </header>
    <ol class="refund-timeline">
      <li v-for="entry in timeline" :key="entry.key">
        <div class="refund-event">
          <h3>{{ entry.title }}</h3>
          <time :datetime="entry.at">{{ refundTime(entry.at) }}</time>
        </div>
        <p v-if="entry.category" class="event-category">{{ entry.category }}</p>
        <p v-if="entry.reason" class="event-reason">{{ entry.reason }}</p>
      </li>
    </ol>
  </section>
</template>

<script setup>
import { computed } from 'vue'
import { REFUND_REASONS, refundTime } from '../../utils/refund'

const props = defineProps({ refund: { type: Object, required: true } })

const timeline = computed(() => {
  const record = props.refund
  const refundNotes = []
  if (record.order.paymentMethod === 1) refundNotes.push('模拟退款完成')
  if (record.couponReturned === true) refundNotes.push('原红包已退回')
  if (record.couponReturned === false) refundNotes.push('原红包已过期')

  return [
    {
      key: 'application',
      title: '顾客提交退款申请',
      at: record.appliedAt,
      category: REFUND_REASONS[record.category],
      reason: record.customerReason,
    },
    {
      key: 'merchant',
      title: record.merchantApproved ? '商家同意退款' : '拒绝退款',
      at: record.merchantReviewedAt,
      reason: record.merchantReason,
    },
    {
      key: 'received',
      title: record.appealReason ? '顾客申请平台介入' : '商家处理逾期，系统转平台',
      at: record.platformReceivedAt,
      reason: record.appealReason,
    },
    {
      key: 'platform',
      title: record.platformApproved ? '平台支持退款' : '平台驳回退款申请',
      at: record.platformReviewedAt,
      reason: record.platformReason,
    },
    { key: 'refund', title: '已退款', at: record.refundedAt, reason: refundNotes.join(' · ') },
    { key: 'withdrawal', title: '顾客撤回申请', at: record.withdrawnAt },
  ].filter((entry) => entry.at).reverse()
})
</script>

<style scoped>
.refund-timeline {
  margin: 20px 0 0;
  padding: 0;
  list-style: none;
}

.refund-timeline li {
  position: relative;
  padding: 0 0 22px 25px;
}

.refund-timeline li:not(:last-child)::before {
  position: absolute;
  top: 11px;
  bottom: -7px;
  left: 4px;
  width: 1px;
  background: #ded3c8;
  content: '';
}

.refund-timeline li::after {
  position: absolute;
  top: 7px;
  left: 0;
  width: 9px;
  height: 9px;
  border: 1px solid #a89789;
  border-radius: 50%;
  background: #fff;
  content: '';
}

.refund-timeline li:first-child::after {
  border-color: #9e622d;
  background: #b97739;
  box-shadow: 0 0 0 3px #f8eadb;
}

.refund-timeline li:last-child { padding-bottom: 0; }

.refund-event {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 0.2rem 1rem;
}

.refund-event h3 {
  margin: 0;
  color: var(--ink-primary);
  font-size: 0.95rem;
}

.refund-event time {
  color: var(--ink-secondary);
  font-size: 0.8rem;
}

.event-category,
.event-reason {
  margin: 0.35rem 0 0;
  color: var(--ink-secondary);
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.event-category { color: #805125; font-size: 0.83rem; font-weight: 600; }
</style>
