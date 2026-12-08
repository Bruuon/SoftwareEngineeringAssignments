<template>
  <button
    class="copy-button"
    :class="{ copied }"
    type="button"
    :aria-label="message || label"
    :disabled="text == null || text === ''"
    @click="copy"
  >
    <span class="copy-icon" aria-hidden="true">
      <AppIcon name="copy" class="clip" :size="14" />
      <AppIcon name="check" class="check" :size="14" />
    </span>
    <span class="copy-window" aria-hidden="true">
      <span class="copy-labels"
        ><span>{{ label }}</span
        ><span>已复制</span></span
      >
    </span>
    <span v-if="failed" class="copy-error">复制失败</span>
    <span class="announcement" role="status">{{ message }}</span>
  </button>
</template>

<script setup>
import { computed, onBeforeUnmount, ref } from 'vue'
import AppIcon from '../ui/AppIcon.vue'

const props = defineProps({
  text: [String, Number],
  label: { type: String, default: '复制' },
})
const copied = ref(false)
const failed = ref(false)
const message = computed(() => {
  if (copied.value) {
    return '已复制'
  }
  if (failed.value) {
    return '复制失败，请手动选择并复制'
  }
  return ''
})
let timer
let disposed = false

function copySelection(text) {
  const previous = document.activeElement
  const input = document.createElement('textarea')
  input.value = text
  input.style.position = 'fixed'
  input.style.opacity = '0'
  document.body.appendChild(input)
  try {
    input.select()
    return Boolean(document.execCommand?.('copy'))
  } finally {
    input.remove()
    previous?.focus?.({ preventScroll: true })
  }
}

async function copy() {
  clearTimeout(timer)
  const value = String(props.text)
  let success
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(value)
      success = true
    } else {
      success = copySelection(value)
    }
  } catch {
    success = false
  }
  if (disposed) {
    return
  }
  copied.value = success
  failed.value = !success
  timer = setTimeout(() => {
    copied.value = false
    failed.value = false
  }, 1600)
}

onBeforeUnmount(() => {
  disposed = true
  clearTimeout(timer)
})
</script>

<style scoped>
.copy-button {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 7px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
  color: var(--ink-secondary);
  font: inherit;
  font-size: 12px;
  white-space: nowrap;
  cursor: pointer;
}

.copy-icon {
  display: grid;
  place-items: center;
}

.copy-icon svg {
  grid-area: 1 / 1;
  transition:
    scale 350ms var(--spring),
    opacity 200ms;
}

.copy-icon .check {
  color: var(--status-sage);
  stroke-dasharray: 32;
  stroke-dashoffset: 32;
  opacity: 0;
  transition:
    stroke-dashoffset 350ms var(--ease-out) 80ms,
    opacity 80ms;
}

.copied .clip {
  scale: 0.4;
  opacity: 0;
}

.copied .check {
  stroke-dashoffset: 0;
  opacity: 1;
}

.copy-window {
  height: 1.5em;
  overflow: hidden;
}

.copy-labels {
  display: grid;
  line-height: 1.5;
  transition: translate 350ms var(--spring);
}

.copied .copy-labels {
  translate: 0 -50%;
  color: var(--status-sage);
}

.copy-error {
  color: var(--status-clay);
}

.announcement {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
}

@media (prefers-reduced-motion: reduce) {
  .copy-icon svg,
  .copy-icon .check,
  .copy-labels {
    transition: none;
  }
}
</style>
