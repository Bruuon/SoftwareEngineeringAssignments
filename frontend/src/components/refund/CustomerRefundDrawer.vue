<template>
  <el-drawer
    :model-value="modelValue"
    :title="showProgress ? '退款进度' : '申请退款'"
    size="min(100vw, 34rem)"
    :show-close="!busy"
    :close-on-click-modal="!busy"
    :close-on-press-escape="!busy"
    @update:model-value="$emit('update:modelValue', $event)"
  >
    <div class="refund-drawer-content">
      <p v-if="error" class="refund-error" role="alert">{{ error }}</p>
      <p v-if="loading && !refund" role="status">正在读取退款记录</p>
      <template v-else-if="showProgress">
        <RefundProgress v-if="refund" :refund="refund" />
        <div class="refund-actions">
          <el-button :disabled="busy || loading" @click="loadProgress">刷新进度</el-button>
          <el-button
            v-if="refund?.order.refundStatus === 'MERCHANT_PENDING'"
            :disabled="busy"
            @click="withdraw"
          >撤回申请</el-button>
          <el-button
            v-if="refund?.order.refundStatus === 'MERCHANT_REJECTED' && !writingAppeal"
            type="primary"
            :disabled="busy"
            @click="writingAppeal = true"
          >申请平台介入</el-button>
        </div>
        <form v-if="writingAppeal && refund?.order.refundStatus === 'MERCHANT_REJECTED'" class="refund-form" @submit.prevent="submitAppeal">
          <label>
            申诉理由
            <textarea v-model="appealReason" rows="4" maxlength="300" required :disabled="busy" placeholder="请说明对商家处理结果的异议"></textarea>
          </label>
          <div class="refund-actions">
            <el-button native-type="submit" type="primary" :loading="busy" :disabled="!appealReason.trim()">提交申诉</el-button>
            <el-button :disabled="busy" @click="writingAppeal = false">返回</el-button>
          </div>
        </form>
      </template>
      <template v-else>
        <div>
          <div>预计退款 {{ refundMoney(order.payableAmount) }}</div>
          <div>退款去向 {{ refundDestination(order.paymentMethod, order.payableAmount) }}</div>
          <p v-if="order.couponCode">有效红包随整单退款退回，保留原有效期。</p>
        </div>
        <form class="refund-form" @submit.prevent="submitApplication">
          <label>
            退款原因
            <select v-model="category" required :disabled="busy">
              <option value="" disabled>请选择</option>
              <option v-for="(label, value) in REFUND_REASONS" :key="value" :value="value">{{ label }}</option>
            </select>
          </label>
          <label>
            具体说明
            <textarea v-model="reason" rows="4" maxlength="300" required :disabled="busy" placeholder="请描述遇到的问题"></textarea>
          </label>
          <div class="refund-actions">
            <el-button native-type="submit" type="primary" :loading="busy" :disabled="!category || !reason.trim()">提交申请</el-button>
          </div>
        </form>
      </template>
    </div>
  </el-drawer>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { ElMessageBox } from 'element-plus'
import RefundProgress from './RefundProgress.vue'
import { appealRefund, applyForRefund, getCustomerRefund, withdrawRefund } from '../../api/refund'
import { REFUND_REASONS, refundDestination, refundMoney } from '../../utils/refund'

const props = defineProps({
  modelValue: Boolean,
  order: { type: Object, required: true },
})
const emit = defineEmits(['update:modelValue', 'changed'])

const refund = ref(null)
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const category = ref('')
const reason = ref('')
const appealReason = ref('')
const writingAppeal = ref(false)
const showProgress = computed(() => Boolean(props.order.refundStatus || refund.value))

async function loadProgress() {
  loading.value = true
  error.value = ''
  try {
    refund.value = await getCustomerRefund(props.order.id)
    emit('changed', refund.value.order.refundStatus)
  } catch (failure) {
    error.value = failure.message || '退款记录加载失败'
  } finally {
    loading.value = false
  }
}

watch(() => props.modelValue, (open) => {
  if (!open) return
  error.value = ''
  if (showProgress.value) loadProgress()
}, { immediate: true })

async function change(operation, status) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    await operation()
    writingAppeal.value = false
    emit('changed', status)
    await loadProgress()
  } catch (failure) {
    error.value = failure.message || '提交失败，请重试'
    try {
      refund.value = await getCustomerRefund(props.order.id)
      emit('changed', refund.value.order.refundStatus)
    } catch {
      // 读取失败时保留草稿和提交错误。
    }
  } finally {
    busy.value = false
  }
}

function submitApplication() {
  if (category.value && reason.value.trim()) {
    return change(() => applyForRefund(props.order.id, { category: category.value, reason: reason.value.trim() }), 'MERCHANT_PENDING')
  }
}

function submitAppeal() {
  if (appealReason.value.trim()) {
    return change(() => appealRefund(props.order.id, { reason: appealReason.value.trim() }), 'PLATFORM_PENDING')
  }
}

async function withdraw() {
  try {
    await ElMessageBox.confirm('撤回后，本单的自助退款申请将结束。', '撤回退款申请', {
      confirmButtonText: '确认撤回',
      cancelButtonText: '继续等待',
      type: 'warning',
    })
  } catch {
    return
  }
  await change(() => withdrawRefund(props.order.id), 'WITHDRAWN')
}
</script>

<style src="./refund-drawer.css" scoped></style>
