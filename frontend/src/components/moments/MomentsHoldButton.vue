<template>
  <button
    ref="control"
    class="hold"
    type="button"
    :class="{ holding, confirmed }"
    :disabled="disabled"
    :aria-label="confirmed ? '已确认' : undefined"
    :style="{ '--hold-width': width }"
    @pointerdown="start"
    @pointerup="release"
    @pointercancel="release"
    @pointerleave="release"
    @lostpointercapture="release"
    @blur="release"
    @contextmenu.prevent
    @click="handleClick"
  >
    <span ref="fill" class="hold-fill" aria-hidden="true"></span>
    <span class="hold-label">
      <AppIcon name="trash" :size="15" />
      <span>按住<slot /></span>
    </span>
    <AppIcon class="hold-check" name="check" :size="20" />
  </button>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import AppIcon from '../ui/AppIcon.vue'
import { motionEnabled, springValue } from '../../utils/motion'

const props = defineProps({ disabled: Boolean })
const emit = defineEmits(['confirm'])
const control = ref(null)
const fill = ref(null)
const holding = ref(false)
const confirmed = ref(false)
const width = ref('auto')
const duration = 850
let holdTimer
let resetTimer
let progress
let pointerId
const level = springValue([0], ([value]) => {
  if (fill.value) {
    fill.value.style.scale = Math.min(1, Math.max(0, value)) + ' 1'
  }
})

function start(event) {
  if (event.button !== 0 || event.isPrimary === false || props.disabled || confirmed.value) {
    return
  }
  if (holding.value) {
    return
  }
  pointerId = event.pointerId
  holding.value = true
  width.value = control.value.offsetWidth + 'px'
  level.stop()
  if (motionEnabled()) {
    progress = fill.value?.animate?.(
      [{ scale: fill.value.style.scale || '0 1' }, { scale: '1 1' }],
      { duration, easing: 'cubic-bezier(.45,0,.6,1)', fill: 'forwards' },
    )
  } else {
    level.set([1])
  }
  holdTimer = setTimeout(confirm, duration)
}

function release(event) {
  if (!holding.value) {
    return
  }
  if (event?.pointerId != null && event.pointerId !== pointerId) {
    return
  }
  clearTimeout(holdTimer)
  holding.value = false
  const fraction = parseFloat(getComputedStyle(fill.value).scale) || 0
  progress?.cancel()
  level.set([fraction])
  level.to([0])
  width.value = 'auto'
}

function confirm() {
  if (props.disabled || confirmed.value) {
    return
  }
  clearTimeout(holdTimer)
  holding.value = false
  confirmed.value = true
  progress?.cancel()
  level.set([1])
  resetTimer = setTimeout(() => {
    confirmed.value = false
    width.value = 'auto'
    level.set([0])
  }, 1400)
  emit('confirm')
}

function handleClick(event) {
  // Keyboard and assistive technology activate native buttons without a pointer sequence.
  if (event.detail === 0) {
    confirm()
  }
}

onMounted(() => {
  window.addEventListener('blur', release)
  document.addEventListener('visibilitychange', release)
})

watch(
  () => props.disabled,
  (disabled) => {
    if (disabled) {
      release()
    }
  },
)

onBeforeUnmount(() => {
  window.removeEventListener('blur', release)
  document.removeEventListener('visibilitychange', release)
  clearTimeout(holdTimer)
  clearTimeout(resetTimer)
  progress?.cancel()
  level.stop()
})
</script>

<style scoped>
.hold {
  position: relative;
  display: inline-grid;
  flex: none;
  place-items: center;
  height: 38px;
  width: var(--hold-width);
  box-sizing: border-box;
  padding: 0 13px;
  overflow: hidden;
  border: 1px solid rgba(200, 75, 49, 0.32);
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
  color: var(--status-clay);
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  user-select: none;
  -webkit-user-select: none;
  touch-action: manipulation;
  cursor: pointer;
  transition: width 480ms var(--spring);
}

.hold-fill {
  position: absolute;
  inset: 0;
  scale: 0 1;
  transform-origin: left center;
  background: var(--status-clay-bg);
}

.hold-label {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  white-space: nowrap;
  transition: opacity 180ms;
}

.holding .hold-label {
  animation: tremble 110ms linear 470ms infinite;
}

.hold-check {
  position: absolute;
  opacity: 0;
  stroke-dasharray: 24;
  stroke-dashoffset: 24;
  transition: stroke-dashoffset 400ms var(--ease-out);
}

.hold.confirmed {
  width: 38px;
  background: var(--status-clay-bg);
}

.confirmed .hold-check {
  opacity: 1;
  stroke-dashoffset: 0;
}

.confirmed .hold-fill,
.confirmed .hold-label {
  opacity: 0;
}

.hold:disabled {
  opacity: 0.5;
  cursor: default;
}

@keyframes tremble {
  30% {
    translate: -0.6px 0;
  }
  70% {
    translate: 0.6px 0;
  }
}

@media (prefers-reduced-motion: reduce) {
  .hold,
  .hold-label,
  .hold-check {
    animation: none;
    transition: none;
  }
}
</style>
