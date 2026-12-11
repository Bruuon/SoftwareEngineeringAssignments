<template>
  <ol class="refund-stepper" aria-label="退款办理进度">
    <li
      v-for="(step, index) in steps"
      :key="step.key"
      :class="{ complete: isComplete(index), current: index === activeIndex }"
      :aria-current="index === activeIndex ? 'step' : undefined"
    >
      <span class="step-marker" aria-hidden="true">
        <AppIcon v-if="isComplete(index)" name="check" :size="15" />
      </span>
      <span class="step-label">{{ step.label }}</span>
      <span v-if="isComplete(index)" class="sr-only">已完成</span>
    </li>
  </ol>
</template>

<script setup>
import { computed } from 'vue'
import AppIcon from '../ui/AppIcon.vue'

const props = defineProps({ status: String, platformReceived: Boolean })

const steps = computed(() => {
  const application = { key: 'application', label: '提交申请' }
  if (props.status === 'WITHDRAWN') return [application, { key: 'result', label: '撤回申请' }]

  const result = [application, { key: 'merchant', label: '商家处理' }]
  if (props.platformReceived || ['PLATFORM_PENDING', 'PLATFORM_REJECTED'].includes(props.status)) {
    result.push({ key: 'platform', label: '平台处理' })
  }
  result.push({ key: 'result', label: '处理结果' })
  return result
})

const activeIndex = computed(() => {
  if (!props.status) return 0
  if (props.status === 'MERCHANT_PENDING') return 1
  if (props.status === 'PLATFORM_PENDING') return 2
  return steps.value.length - 1
})

const finished = computed(() => ['REFUNDED', 'PLATFORM_REJECTED', 'WITHDRAWN'].includes(props.status))

function isComplete(index) {
  return index < activeIndex.value || (index === activeIndex.value && finished.value)
}
</script>

<style scoped>
.refund-stepper {
  --marker-size: 30px;
  display: grid;
  grid-auto-flow: column;
  grid-auto-columns: minmax(0, 1fr);
  margin: 0;
  padding: 15px 4px;
  border: 1px solid rgb(255 255 255 / 12%);
  border-radius: 16px;
  background: rgb(30 21 15 / 26%);
  list-style: none;
}

.refund-stepper li {
  position: relative;
  display: grid;
  justify-items: center;
  gap: 8px;
  min-width: 0;
  text-align: center;
}

.refund-stepper li:not(:last-child)::after {
  position: absolute;
  top: calc(var(--marker-size) / 2 - 1px);
  left: calc(50% + var(--marker-size) / 2 + 7px);
  width: calc(100% - var(--marker-size) - 14px);
  height: 2px;
  border-radius: 2px;
  background: rgb(255 255 255 / 20%);
  content: '';
}

.refund-stepper li.complete::after {
  background: #e7ae61;
}

.step-marker {
  display: grid;
  width: var(--marker-size);
  height: var(--marker-size);
  place-items: center;
  border: 2px solid #b7a696;
  border-radius: 50%;
  color: #282018;
}

.current .step-marker {
  border-color: #ffd28f;
  background: #ffd28f;
  box-shadow: inset 0 0 0 6px #493326, 0 0 0 4px rgb(255 210 143 / 15%);
}

.complete .step-marker {
  border-color: #ffd28f;
  background: #ffd28f;
  box-shadow: none;
}

.step-label {
  color: #e4d6ca;
  font-size: clamp(0.72rem, 1.8vw, 0.86rem);
  line-height: 1.35;
}

.current .step-label {
  color: #fff2d9;
  font-weight: 700;
}
</style>
