<template>
  <div class="leaf-viewport">
    <div
      ref="rail"
      class="leaf-tabs"
      role="tablist"
      :aria-label="ariaLabel"
      :style="{ '--count': options.length || 1, '--index': selectedIndex }"
    >
      <span v-show="selectedIndex >= 0" ref="leaf" class="tab-leaf" aria-hidden="true"></span>
      <button
        v-for="(option, index) in options"
        :key="option.value"
        type="button"
        role="tab"
        :aria-selected="index === selectedIndex"
        :tabindex="index === focusIndex ? 0 : -1"
        :disabled="option.disabled"
        @click="select(option)"
        @keydown="navigate($event, index)"
      >
        {{ option.label }}
      </button>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { motionEnabled } from '../../utils/motion'

const props = defineProps({
  modelValue: [String, Number, Boolean],
  options: { type: Array, required: true },
  ariaLabel: { type: String, default: '选择分类' },
})
const emit = defineEmits(['update:modelValue', 'change'])
const rail = ref(null)
const leaf = ref(null)
let flip

const selectedIndex = computed(() =>
  props.options.findIndex((item) => item.value === props.modelValue),
)
const focusIndex = computed(() => {
  if (selectedIndex.value >= 0 && !props.options[selectedIndex.value].disabled) {
    return selectedIndex.value
  }
  return props.options.findIndex((item) => !item.disabled)
})

function select(option) {
  if (!option || option.disabled || option.value === props.modelValue) {
    return
  }
  emit('update:modelValue', option.value)
  emit('change', option.value)
}

function navigate(event, index) {
  const enabled = props.options.map((item, i) => (item.disabled ? -1 : i)).filter((i) => i >= 0)
  const position = enabled.indexOf(index)
  const last = enabled.length - 1
  const positions = {
    Home: 0,
    End: last,
    ArrowLeft: (position + last) % enabled.length,
    ArrowRight: (position + 1) % enabled.length,
  }
  if (!(event.key in positions) || !enabled.length) {
    return
  }
  event.preventDefault()
  const target = enabled[positions[event.key]]
  rail.value.querySelectorAll('button')[target]?.focus()
  select(props.options[target])
}

watch(selectedIndex, (next, previous) => {
  flip?.cancel()
  if (next < 0 || previous < 0 || !motionEnabled()) {
    return
  }
  const turn = next > previous ? -180 : 180
  const midpoint = (previous + next) * 50
  flip = leaf.value?.animate?.(
    [
      { transform: `translateX(${previous * 100}%) rotateY(0deg)`, filter: 'brightness(1)' },
      {
        transform: `translateX(${midpoint}%) translateZ(14px) rotateY(${turn / 2}deg) scaleY(1.08)`,
        filter: 'brightness(.82)',
        offset: 0.5,
      },
      { transform: `translateX(${next * 100}%) rotateY(${turn}deg)`, filter: 'brightness(1)' },
    ],
    { duration: 460, easing: 'cubic-bezier(.45,.05,.25,1)' },
  )
})
onBeforeUnmount(() => flip?.cancel())
</script>

<style scoped>
.leaf-viewport {
  min-width: 0;
  max-width: 100%;
  overflow-x: auto;
  scrollbar-width: thin;
}

.leaf-tabs {
  position: relative;
  display: inline-grid;
  grid-template-columns: repeat(var(--count), 1fr);
  width: max-content;
  min-width: min(100%, 180px);
  padding: 3px;
  border-radius: 12px;
  background: var(--rail-bg);
  perspective: 260px;
}

.tab-leaf {
  position: absolute;
  inset: 3px auto 3px 3px;
  width: calc((100% - 6px) / var(--count));
  border-radius: 9px;
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
  transform: translateX(calc(var(--index) * 100%));
  pointer-events: none;
}

.leaf-tabs button {
  position: relative;
  height: 34px;
  padding: 0 12px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--ink-secondary);
  font: inherit;
  font-size: 13px;
  white-space: nowrap;
  cursor: pointer;
}

.leaf-tabs button[aria-selected='true'] {
  color: var(--ink-primary);
  font-weight: 700;
}

.leaf-tabs button:focus-visible {
  outline: 2px solid var(--accent-amber-hover);
  outline-offset: -2px;
}

.leaf-tabs button:disabled {
  opacity: 0.45;
  cursor: default;
}
</style>
