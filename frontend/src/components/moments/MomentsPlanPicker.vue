<template>
  <div
    class="plans"
    role="radiogroup"
    :aria-label="ariaLabel"
    :style="{ '--count': options.length || 1, '--index': selectedIndex }"
  >
    <label v-for="option in options" :key="option.value" class="plan">
      <input
        type="radio"
        :name="name || groupId"
        :value="option.value"
        :checked="modelValue === option.value"
        :disabled="option.disabled"
        @change="choose(option.value)"
      />
      <slot name="option" :option="option" :selected="modelValue === option.value">
        <strong>{{ option.label }}</strong>
        <small v-if="option.description">{{ option.description }}</small>
      </slot>
    </label>
    <span v-show="selectedIndex >= 0" ref="ring" class="plan-ring" aria-hidden="true">
      <span class="plan-check"><AppIcon name="check" :size="13" /></span>
    </span>
  </div>
</template>

<script setup>
import { computed, ref, useId, watch } from 'vue'
import AppIcon from '../ui/AppIcon.vue'
import { motionEnabled } from '../../utils/motion'

const props = defineProps({
  modelValue: [String, Number, Boolean],
  options: { type: Array, required: true },
  name: String,
  ariaLabel: { type: String, default: '选择方案' },
})
const emit = defineEmits(['update:modelValue', 'change'])
const groupId = useId()
const ring = ref(null)
const selectedIndex = computed(() =>
  props.options.findIndex((item) => item.value === props.modelValue),
)

function choose(value) {
  emit('update:modelValue', value)
  emit('change', value)
}

watch(selectedIndex, (next, previous) => {
  if (!ring.value || !motionEnabled() || next < 0 || previous < 0) {
    return
  }
  ring.value.classList.remove('moving')
  void ring.value.offsetWidth
  ring.value.classList.add('moving')
})
</script>

<style scoped>
.plans {
  --plan-gap: 8px;
  position: relative;
  display: grid;
  grid-template-columns: repeat(var(--count), minmax(0, 1fr));
  gap: var(--plan-gap);
  min-width: 0;
}

.plan {
  position: relative;
  display: grid;
  align-content: center;
  gap: 4px;
  min-height: 64px;
  padding: 12px;
  border: 1px solid var(--border-hairline);
  border-radius: 14px;
  background: var(--bg-surface);
  color: var(--ink-primary);
  cursor: pointer;
}

.plan input {
  position: absolute;
  width: 1px;
  height: 1px;
  opacity: 0;
}

.plan:has(input:focus-visible) {
  outline: 2px solid var(--accent-amber-hover);
  outline-offset: 3px;
}

.plan:has(input:disabled) {
  opacity: 0.5;
  cursor: default;
}

.plan strong {
  font-size: 14px;
  font-weight: 700;
}

.plan small {
  color: var(--ink-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.plan-ring {
  position: absolute;
  inset: 0 auto 0 0;
  width: calc((100% + var(--plan-gap)) / var(--count) - var(--plan-gap));
  box-sizing: border-box;
  border: 2px solid var(--bg-espresso);
  border-radius: 14px;
  pointer-events: none;
  translate: calc(var(--index) * (100% + var(--plan-gap))) 0;
  transition: translate 500ms var(--spring);
}

.plan-ring.moving {
  animation: ring-squash 500ms var(--ease-out);
}

.plan-check {
  position: absolute;
  top: -7px;
  right: -5px;
  display: grid;
  place-items: center;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: var(--bg-espresso);
  color: var(--on-espresso);
}

@keyframes ring-squash {
  40% {
    scale: 1.08 0.94;
  }
}

@media (prefers-reduced-motion: reduce) {
  .plan-ring,
  .plan-ring.moving {
    animation: none;
    transition: none;
  }
}
</style>
