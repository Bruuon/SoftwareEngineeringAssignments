<template>
  <div class="refund-case">
    <RouterLink :to="backLocation" class="case-back">
      <AppIcon name="arrow-left" :size="17" /> {{ configuration.backLabel }}
    </RouterLink>

    <header class="case-hero">
      <div class="case-heading">
        <span class="case-heading-icon"><AppIcon name="receipt" :size="24" /></span>
        <div class="case-heading-text">
          <h1 ref="heading" tabindex="-1">{{ title }}</h1>
          <p v-if="summary?.shopName">{{ summary.shopName }}</p>
        </div>
        <RefundStatusTag class="case-heading-status" :status="status" />
      </div>
      <RefundStepper
        v-if="canApply || hasCase"
        :status="status"
        :platform-received="Boolean(refund?.platformReceivedAt)"
      />
    </header>

    <p v-if="notice" class="case-notice" role="status">
      <AppIcon name="check" :size="17" /> {{ notice }}
    </p>
    <p v-if="actionError" class="case-notice case-error" role="alert">{{ actionError }}</p>
    <div v-if="loadError" class="case-notice case-error" role="alert">
      <span>{{ loadError }}</span>
      <button class="case-button secondary" type="button" :disabled="loading || busy" @click="loadCase">
        重新加载
      </button>
    </div>

    <div v-if="summary" class="case-columns" :class="{ applying: canApply }" :aria-busy="loading || busy">
      <div class="case-main">
        <section v-if="canApply" class="refund-panel" aria-labelledby="application-heading">
          <header class="panel-heading">
            <h2 id="application-heading">退款原因</h2>
            <p>请选择最符合的情况，并补充说明。</p>
          </header>
          <form class="case-form" @submit.prevent="submitApplication">
            <fieldset class="case-options">
              <legend class="sr-only">退款原因</legend>
              <label v-for="(label, value) in REFUND_REASONS" :key="value" class="case-option">
                <input v-model="category" type="radio" name="refund-category" :value="value" :disabled="busy" />
                <span>{{ label }}</span>
              </label>
            </fieldset>
            <label class="case-text-label">
              <span>具体说明 <span class="case-count">{{ reason.length }}/300</span></span>
              <textarea v-model="reason" name="refund-reason" rows="5" maxlength="300" required
                :disabled="busy" placeholder="请描述遇到的问题，便于商家核对"></textarea>
            </label>
            <div class="case-actions">
              <button class="case-button primary" type="submit" :disabled="busy || !category || !reason.trim()">
                {{ busy ? '正在提交…' : '提交申请' }}
              </button>
            </div>
          </form>
        </section>

        <section v-if="refund && status === 'MERCHANT_PENDING'" class="refund-panel case-deadline">
          <div class="panel-heading">
            <h2>等待商家处理</h2>
            <p>处理截止时间 {{ refundTime(refund.merchantDueAt) }}，逾期转平台处理。</p>
          </div>
          <button v-if="isCustomer" class="case-button secondary" type="button" :disabled="busy" @click="withdraw">
            撤回申请
          </button>
        </section>

        <section v-if="isCustomer && status === 'MERCHANT_REJECTED'" class="refund-panel" aria-labelledby="appeal-heading">
          <header class="panel-heading">
            <h2 id="appeal-heading">申请平台介入</h2>
            <p>如对商家处理结果有异议，可补充说明并提交平台审核。</p>
          </header>
          <form v-if="writingAppeal" class="case-form" @submit.prevent="submitAppeal">
            <label class="case-text-label">
              <span>申诉理由 <span class="case-count">{{ appealReason.length }}/300</span></span>
              <textarea v-model="appealReason" name="appeal-reason" rows="4" maxlength="300" required
                :disabled="busy" placeholder="请说明你对处理结果的异议"></textarea>
            </label>
            <div class="case-actions">
              <button class="case-button primary" type="submit" :disabled="busy || !appealReason.trim()">
                {{ busy ? '正在提交…' : '提交申诉' }}
              </button>
              <button class="case-button secondary" type="button" :disabled="busy" @click="writingAppeal = false">取消</button>
            </div>
          </form>
          <div v-else class="case-actions">
            <button class="case-button primary" type="button" :disabled="busy" @click="writingAppeal = true">
              申请平台介入 <AppIcon name="arrow-right" :size="16" />
            </button>
          </div>
        </section>

        <RefundProgress v-if="refund" :refund="refund" />

        <section v-if="!isCustomer && refund?.canReview" class="refund-panel" aria-labelledby="review-heading">
          <header class="panel-heading">
            <h2 id="review-heading">{{ configuration.reviewHeading }}</h2>
            <p>处理理由会与结果一起展示给顾客。</p>
          </header>
          <form class="case-form" @submit.prevent="submitReview">
            <fieldset class="case-options">
              <legend class="sr-only">处理结果</legend>
              <label class="case-option">
                <input v-model="decision" type="radio" name="refund-decision" :value="true" :disabled="busy" />
                <span>{{ configuration.approveLabel }}</span>
              </label>
              <label class="case-option">
                <input v-model="decision" type="radio" name="refund-decision" :value="false" :disabled="busy" />
                <span>{{ configuration.rejectLabel }}</span>
              </label>
            </fieldset>
            <label class="case-text-label">
              <span>处理理由 <span class="case-count">{{ reason.length }}/300</span></span>
              <textarea v-model="reason" name="review-reason" rows="4" maxlength="300" required
                :disabled="busy" placeholder="请说明作出该决定的依据"></textarea>
            </label>
            <div class="case-actions">
              <button class="case-button primary" type="submit" :disabled="busy || decision === null || !reason.trim()">
                {{ busy ? '正在提交…' : '提交处理结果' }}
              </button>
            </div>
          </form>
        </section>

        <p v-if="isCustomer && !canApply && !hasCase" class="refund-panel case-state" role="status">
          当前订单暂不可申请退款。
        </p>
      </div>

      <aside class="refund-panel case-summary" aria-labelledby="summary-heading">
        <header class="panel-heading summary-heading">
          <h2 id="summary-heading">退款明细</h2>
          <AppIcon name="wallet" :size="21" />
        </header>
        <div class="case-amount">
          <span>{{ status === 'REFUNDED' ? '已退金额' : '整单退款金额' }}</span>
          <strong>{{ refundMoney(summary.amount) }}</strong>
        </div>
        <dl class="summary-facts">
          <div><dt>退款去向</dt><dd>{{ refundDestination(summary.paymentMethod, summary.amount) }}</dd></div>
          <div><dt>订单号</dt><dd>{{ summary.orderNo }}</dd></div>
          <div><dt>履约状态</dt><dd>{{ getOrderStatusText(summary.orderStatus) }}</dd></div>
          <div v-if="summary.dispatchedAt"><dt>派送时间</dt><dd>{{ refundTime(summary.dispatchedAt) }}</dd></div>
          <div v-if="summary.completedAt"><dt>完成时间</dt><dd>{{ refundTime(summary.completedAt) }}</dd></div>
        </dl>
        <p v-if="canApply && order?.couponCode" class="summary-note">有效红包随整单退款退回，保留原有效期。</p>
        <details v-if="items.length" class="case-items">
          <summary>商品明细 <span>{{ items.length }} 项</span></summary>
          <ul>
            <li v-for="item in items" :key="item.id">
              <span>{{ item.itemName }} ×{{ item.quantity }}</span>
              <strong>{{ refundMoney(item.amount) }}</strong>
            </li>
          </ul>
        </details>
        <button v-if="hasCase" class="case-button secondary refresh-button" type="button"
          :disabled="loading || busy" @click="loadCase">
          {{ loading ? '正在读取…' : '刷新进度' }}
        </button>
      </aside>
    </div>
    <p v-else-if="loading" class="refund-panel case-state" role="status">正在读取订单售后信息…</p>
  </div>
</template>

<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import AppIcon from '../../components/ui/AppIcon.vue'
import RefundProgress from '../../components/refund/RefundProgress.vue'
import RefundStatusTag from '../../components/refund/RefundStatusTag.vue'
import RefundStepper from '../../components/refund/RefundStepper.vue'
import { getOrderDetail } from '../../api/order'
import {
  appealRefund, applyForRefund, getCustomerRefund, getMerchantRefund, getPlatformRefund,
  reviewMerchantRefund, reviewPlatformRefund, withdrawRefund,
} from '../../api/refund'
import { getOrderStatusText } from '../../utils/orderStatus'
import { REFUND_REASONS, refundDestination, refundMoney, refundTime } from '../../utils/refund'

const props = defineProps({ audience: { type: String, required: true } })
const route = useRoute()
const configurations = {
  customer: {
    backLabel: '返回订单详情',
    load: getCustomerRefund,
  },
  merchant: {
    title: '订单售后',
    backLabel: '返回订单明细',
    backPath: '/merchant/orders',
    load: getMerchantRefund,
    review: reviewMerchantRefund,
    reviewHeading: '处理退款申请',
    approveLabel: '同意退款',
    rejectLabel: '拒绝退款',
  },
  platform: {
    title: '退款裁决',
    backLabel: '返回退款申诉',
    backPath: '/admin/refunds',
    load: getPlatformRefund,
    review: reviewPlatformRefund,
    reviewHeading: '提交平台裁决',
    approveLabel: '支持退款',
    rejectLabel: '驳回退款申请',
  },
}

const heading = ref(null)
const order = ref(null)
const refund = ref(null)
const loading = ref(false)
const busy = ref(false)
const loadError = ref('')
const actionError = ref('')
const notice = ref('')
const category = ref('')
const reason = ref('')
const appealReason = ref('')
const writingAppeal = ref(false)
const decision = ref(null)
const submitted = ref(false)
let latestLoad = 0

const configuration = computed(() => configurations[props.audience])
const isCustomer = computed(() => props.audience === 'customer')
const orderId = computed(() => route.params.id)
const status = computed(() => refund.value?.order.refundStatus ?? order.value?.refundStatus
  ?? (submitted.value ? 'MERCHANT_PENDING' : undefined))
const hasCase = computed(() => Boolean(status.value || submitted.value))
const canApply = computed(() => isCustomer.value && order.value?.canApplyRefund && !hasCase.value)
const title = computed(() => configuration.value.title || (hasCase.value ? '退款进度' : '申请退款'))
const backLocation = computed(() => isCustomer.value
  ? { path: `/customer/orders/${orderId.value}` }
  : { path: configuration.value.backPath, query: route.query })
const summary = computed(() => refund.value?.order ?? (order.value && {
  orderNo: order.value.orderNo,
  shopName: order.value.shopName,
  paymentMethod: order.value.paymentMethod,
  orderStatus: order.value.status,
  amount: order.value.payableAmount ?? order.value.amount,
  dispatchedAt: order.value.dispatchedAt,
  completedAt: order.value.completedAt,
}))
const items = computed(() => refund.value?.items ?? order.value?.details ?? [])

async function loadCase() {
  const version = ++latestLoad
  const id = orderId.value
  loading.value = true
  loadError.value = ''
  try {
    if (isCustomer.value) {
      const data = await getOrderDetail(id)
      if (version !== latestLoad) return
      order.value = data
      if (!data.refundStatus && !submitted.value) {
        refund.value = null
        return
      }
    }
    const data = await configuration.value.load(id)
    if (version === latestLoad) refund.value = data
  } catch (failure) {
    if (version === latestLoad) loadError.value = failure.message || '退款信息加载失败'
  } finally {
    if (version === latestLoad) loading.value = false
  }
}

watch([orderId, () => props.audience], () => {
  order.value = null
  refund.value = null
  category.value = ''
  reason.value = ''
  appealReason.value = ''
  writingAppeal.value = false
  decision.value = null
  submitted.value = false
  busy.value = false
  actionError.value = ''
  notice.value = ''
  loadCase()
}, { immediate: true })

async function updateCase(operation, message, { onSuccess, confirmation } = {}) {
  if (busy.value) return
  const id = orderId.value
  busy.value = true
  try {
    if (confirmation) {
      try {
        await ElMessageBox.confirm(confirmation.text, confirmation.title, {
          confirmButtonText: confirmation.confirmLabel,
          cancelButtonText: confirmation.cancelLabel,
          type: 'warning',
        })
      } catch {
        return
      }
    }
    if (orderId.value !== id) return
    actionError.value = ''
    notice.value = ''
    try {
      await operation(id)
      if (orderId.value !== id) return
      notice.value = message
      await onSuccess?.()
    } catch (failure) {
      if (orderId.value === id) actionError.value = failure.message || '提交失败，请重试'
    }
    if (orderId.value === id) await loadCase()
  } finally {
    if (orderId.value === id) busy.value = false
  }
}

function submitApplication() {
  if (!canApply.value || !category.value || !reason.value.trim()) return
  return updateCase(
    (id) => applyForRefund(id, { category: category.value, reason: reason.value.trim() }),
    '退款申请已提交',
    {
      async onSuccess() {
        submitted.value = true
        await nextTick()
        heading.value?.focus({ preventScroll: true })
      },
    },
  )
}

function submitAppeal() {
  if (status.value !== 'MERCHANT_REJECTED' || !appealReason.value.trim()) return
  return updateCase(
    (id) => appealRefund(id, { reason: appealReason.value.trim() }),
    '申诉已提交，等待平台处理',
    { onSuccess() { writingAppeal.value = false } },
  )
}

function withdraw() {
  return updateCase(withdrawRefund, '退款申请已撤回', {
    confirmation: {
      text: '撤回后，本单的自助退款申请将结束。',
      title: '撤回退款申请',
      confirmLabel: '确认撤回',
      cancelLabel: '继续等待',
    },
  })
}

function submitReview() {
  if (busy.value || !refund.value?.canReview || decision.value === null || !reason.value.trim()) return
  const approved = decision.value
  const explanation = reason.value.trim()
  const prompt = approved
    ? `确认退回 ${refundMoney(summary.value.amount)}？`
    : '确认拒绝退款？处理理由会向顾客展示。'
  return updateCase(
    (id) => configuration.value.review(id, { approved, reason: explanation }),
    approved ? '已退款' : '处理结果已提交',
    {
      onSuccess() {
        reason.value = ''
        decision.value = null
      },
      confirmation: {
        text: prompt,
        title: configuration.value.reviewHeading,
        confirmLabel: '确认提交',
        cancelLabel: '返回核对',
      },
    },
  )
}
</script>

<style src="./refund-case.css"></style>
