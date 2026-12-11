<template>
  <el-drawer
    :model-value="Boolean(orderId)"
    :title="merchant ? '订单售后' : '平台退款裁决'"
    size="min(100vw, 38rem)"
    :show-close="!busy"
    :close-on-click-modal="!busy"
    :close-on-press-escape="!busy"
    @update:model-value="!$event && $emit('close')"
  >
    <div class="refund-drawer-content">
      <p v-if="error" class="refund-error" role="alert">{{ error }}</p>
      <p v-if="loading" role="status">正在读取退款记录</p>
      <RefundProgress v-if="refund" :refund="refund" />
      <el-button v-if="!loading && !refund" @click="load">重新加载</el-button>
      <form v-if="refund?.canReview" class="refund-form" @submit.prevent>
        <label>
          处理理由
          <textarea
            v-model="reason"
            rows="4"
            maxlength="300"
            :disabled="busy"
            required
            placeholder="所填理由会展示给顾客"
          ></textarea>
        </label>
        <div class="refund-actions">
          <el-button type="primary" :loading="busy" :disabled="!reason.trim()" @click="review(true)">
            {{ merchant ? '同意退款' : '支持退款' }}
          </el-button>
          <el-button type="danger" plain :disabled="busy || !reason.trim()" @click="review(false)">
            {{ merchant ? '拒绝退款' : '驳回退款申请' }}
          </el-button>
        </div>
      </form>
    </div>
  </el-drawer>
</template>

<script setup>
import { ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import RefundProgress from './RefundProgress.vue'
import { getMerchantRefund, getPlatformRefund, reviewMerchantRefund, reviewPlatformRefund } from '../../api/refund'
import { refundMoney } from '../../utils/refund'

const props = defineProps({
  orderId: [Number, String],
  merchant: Boolean,
})
const emit = defineEmits(['close', 'changed'])

const refund = ref(null)
const reason = ref('')
const error = ref('')
const busy = ref(false)
const loading = ref(false)
let latestRequest = 0

async function load() {
  const request = ++latestRequest
  if (!props.orderId) return
  const getRefund = props.merchant ? getMerchantRefund : getPlatformRefund
  loading.value = true
  try {
    const data = await getRefund(props.orderId)
    if (request === latestRequest) refund.value = data
  } catch (failure) {
    if (request === latestRequest) error.value = failure.message || '退款记录加载失败'
  } finally {
    if (request === latestRequest) loading.value = false
  }
}

watch(() => props.orderId, () => {
  refund.value = null
  reason.value = ''
  error.value = ''
  load()
}, { immediate: true })

async function review(approved) {
  if (busy.value || !reason.value.trim() || !refund.value?.canReview) return
  busy.value = true
  try {
    const question = approved ? `确认退回 ${refundMoney(refund.value.order.amount)}？`
      : '确认拒绝退款？处理理由会向顾客展示。'
    try {
      await ElMessageBox.confirm(question, props.merchant ? '确认售后结果' : '确认平台裁决', {
        confirmButtonText: '确认提交',
        cancelButtonText: '返回',
        type: 'warning',
      })
    } catch {
      return
    }

    error.value = ''
    const sendReview = props.merchant ? reviewMerchantRefund : reviewPlatformRefund
    await sendReview(props.orderId, { approved, reason: reason.value.trim() })
    reason.value = ''
    ElMessage.success(approved ? '已退款' : '处理结果已提交')
    emit('changed')
    await load()
  } catch (failure) {
    error.value = failure.message || '处理失败，请重试'
    await load()
    emit('changed')
  } finally {
    busy.value = false
  }
}
</script>

<style src="./refund-drawer.css" scoped></style>
