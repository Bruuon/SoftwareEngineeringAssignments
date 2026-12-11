<template>
  <ol class="refund-stepper" aria-label="退款办理进度">
    <li
      v-for="(step, index) in steps"
      :key="step.key"
      :class="{ complete: isComplete(index), current: index === activeIndex }"
      :aria-current="index === activeIndex ? 'step' : undefined"
    >
      <span class="step-marker" aria-hidden="true">
        <AppIcon v-if="isComplete(index)" name="check" :size="13" />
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
  --marker-size: 24px;
  --step-accent: #315e48;
  --step-line: #ded8d0;
  --step-gap: 8px;
  display: grid;
  grid-auto-flow: column;
  grid-auto-columns: minmax(0, 1fr);
  margin: 0;
  padding: clamp(15px, 2.4vw, 22px) clamp(6px, 2vw, 24px);
  border: 1px solid var(--case-border);
  border-radius: 18px;
  background: var(--bg-surface);
  list-style: none;
}

.refund-stepper li {
  position: relative;
  display: grid;
  justify-items: center;
  gap: 9px;
  min-width: 0;
  text-align: center;
}

.refund-stepper li:not(:last-child)::after {
  position: absolute;
  top: calc(var(--marker-size) / 2 - 0.5px);
  inset-inline-start: calc(50% + var(--marker-size) / 2 + var(--step-gap));
  width: calc(100% - var(--marker-size) - 2 * var(--step-gap));
  height: 1px;
  background: var(--step-line);
  content: '';
}

.refund-stepper li.complete::after {
  background: #829f8c;
}

.step-marker {
  display: grid;
  width: var(--marker-size);
  height: var(--marker-size);
  place-items: center;
  border: 1px solid #c8c0b6;
  border-radius: 50%;
  background: var(--bg-surface);
}

.current .step-marker {
  border: 1.5px solid var(--step-accent);
}

.current:not(.complete) .step-marker::after {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--step-accent);
  content: '';
}

.complete .step-marker {
  border-color: var(--step-accent);
  background: var(--step-accent);
  color: #fff;
}

.step-label {
  color: var(--case-text-muted);
  font-size: clamp(0.73rem, 1.8vw, 0.85rem);
  line-height: 1.45;
}

.current .step-label {
  color: var(--step-accent);
  font-weight: 650;
}
</style>
