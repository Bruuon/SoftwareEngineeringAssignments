<template>
  <component
    :is="asButton ? 'button' : 'label'"
    class="ink-switch"
    :class="{ checked: modelValue, disabled }"
    :type="asButton ? 'button' : undefined"
    :role="asButton ? 'switch' : undefined"
    :aria-label="asButton ? ariaLabel : undefined"
    :aria-checked="asButton ? modelValue : undefined"
    :disabled="asButton && disabled"
    @click="handleClick"
  >
    <input
      v-if="!asButton"
      type="checkbox"
      role="switch"
      :name="name"
      :aria-label="ariaLabel"
      :checked="modelValue"
      :disabled="disabled"
      @change="handleInput($event.target)"
    />
    <span class="ink-track" aria-hidden="true">
      <span class="ink-fill" ref="fill"></span>
      <span ref="splash" class="ink-splash"><i v-for="i in 3" :key="i"></i></span>
      <span class="ink-knob" ref="knob"></span>
    </span>
    <span v-if="$slots.default"><slot /></span>
  </component>
</template>

<script setup>
import { ref, watch } from 'vue'
import { motionEnabled } from '../../utils/motion'

const props = defineProps({
  modelValue: Boolean,
  asButton: Boolean,
  disabled: Boolean,
  name: String,
  ariaLabel: String,
})
const emit = defineEmits(['update:modelValue', 'change'])
const fill = ref(null)
const knob = ref(null)
const splash = ref(null)

function toggle(value) {
  if (props.disabled) {
    return
  }
  emit('update:modelValue', value)
  emit('change', value)
}

function handleClick() {
  if (props.asButton) {
    toggle(!props.modelValue)
  }
}

function handleInput(input) {
  const value = input.checked
  input.checked = props.modelValue
  toggle(value)
}

watch(
  () => props.modelValue,
  (on) => {
    if (!motionEnabled()) {
      return
    }
    const easing = 'cubic-bezier(.2,.75,.25,1)'
    knob.value?.animate?.(
      [
        { scale: '1 1' },
        { scale: '1.3 0.84', offset: 0.32 },
        { scale: '0.94 1.06', offset: 0.68 },
        { scale: '1 1' },
      ],
      { duration: 520, easing: 'cubic-bezier(.3,.7,.4,1)' },
    )
    if (!on) {
      fill.value?.animate?.(
        [
          { clipPath: 'circle(58px at 38px 50%)' },
          { clipPath: 'circle(12px at 38px 50%)', offset: 0.7 },
          { clipPath: 'circle(0px at 38px 50%)' },
        ],
        { duration: 460, easing },
      )
      return
    }

    fill.value?.animate?.(
      [
        { clipPath: 'circle(0px at 14px 50%)' },
        { clipPath: 'circle(9px at 14px 50%)', offset: 0.18 },
        { clipPath: 'circle(58px at 14px 50%)' },
      ],
      { duration: 640, easing },
    )
    Array.from(splash.value?.children || []).forEach((drop, index) => {
      const angle = ((-60 + index * 60) * Math.PI) / 180
      const x = Math.cos(angle) * (12 + index * 2)
      const y = Math.sin(angle) * 11
      drop.animate?.(
        [
          { opacity: 1, transform: 'scale(1)' },
          { opacity: 1, transform: `translate(${x}px, ${y}px) scale(.9)`, offset: 0.55 },
          { opacity: 0, transform: `translate(${x * 1.25}px, ${y * 1.25}px) scale(0)` },
        ],
        { duration: 460, delay: 40 + index * 30, easing },
      )
    })
  },
)
</script>

<style scoped>
.ink-switch {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: flex-start;
  gap: 8px;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--ink-secondary);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}

.ink-switch input {
  position: absolute;
  width: 1px;
  height: 1px;
  opacity: 0;
}

.ink-track {
  position: relative;
  display: inline-block;
  flex: 0 0 52px;
  width: 52px;
  height: 28px;
  border-radius: var(--radius-pill);
  background: var(--rail-bg);
}

.ink-fill {
  position: absolute;
  inset: 0;
  border-radius: inherit;
  background: var(--bg-espresso);
  clip-path: circle(0 at 14px 50%);
}

.checked .ink-fill {
  clip-path: circle(58px at 38px 50%);
}

.ink-knob {
  position: absolute;
  inset: 3px auto auto 3px;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
  transition: translate 460ms var(--spring);
}

.checked .ink-knob {
  translate: 24px 0;
}

.ink-splash i {
  position: absolute;
  top: 12px;
  right: 5px;
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: var(--bg-espresso);
  opacity: 0;
}

.ink-switch:has(input:focus-visible) .ink-track,
.ink-switch:focus-visible .ink-track {
  outline: 2px solid var(--accent-amber-hover);
  outline-offset: 2px;
}

.ink-switch.disabled {
  opacity: 0.5;
  cursor: default;
}

@media (prefers-reduced-motion: reduce) {
  .ink-knob {
    transition: none;
  }
}
</style>
