<template>
  <div ref="stepper" class="stepper" :class="{ compact }">
    <button
      type="button"
      aria-label="减少数量"
      :aria-disabled="modelValue <= min || disabled"
      :disabled="disabled"
      @click="step(-1)"
    >
      <AppIcon name="minus" :size="16" />
    </button>
    <div class="quantity-field">
      <div ref="reels" class="reels" aria-hidden="true">
        <div
          v-for="(digit, index) in digits"
          :key="digits.length - index"
          class="reel"
          :class="{ leading: index === 0 && digit === 0 }"
        >
          <div class="strip" :style="{ transform: offset(digit) }">
            <span v-for="position in 11" :key="position">{{ (position - 1) % 10 }}</span>
          </div>
        </div>
      </div>
      <input
        type="number"
        inputmode="numeric"
        :aria-label="ariaLabel"
        :value="modelValue"
        :min="min"
        :max="max"
        :disabled="disabled"
        @change="edit($event.target)"
        @focus="$event.target.select()"
      />
    </div>
    <button
      type="button"
      aria-label="增加数量"
      :aria-disabled="modelValue >= max || disabled"
      :disabled="disabled"
      @click="step(1)"
    >
      <AppIcon name="plus" :size="16" />
    </button>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import AppIcon from '../ui/AppIcon.vue'
import { motionEnabled } from '../../utils/motion'

const props = defineProps({
  modelValue: { type: Number, required: true },
  min: { type: Number, default: 0 },
  max: { type: Number, default: Number.MAX_SAFE_INTEGER },
  disabled: Boolean,
  compact: Boolean,
  ariaLabel: { type: String, default: '商品数量' },
})
const emit = defineEmits(['update:modelValue', 'change'])
const reels = ref(null)
const stepper = ref(null)
const digits = computed(() => String(props.modelValue).padStart(2, '0').split('').map(Number))

function offset(digit) {
  return `translateY(calc(-${digit} * var(--line)))`
}

function submit(value) {
  if (props.disabled || value === props.modelValue) {
    return
  }
  emit('update:modelValue', value)
  emit('change', value)
}

function step(delta) {
  if (props.disabled) {
    return
  }
  const value = props.modelValue + delta
  if (value >= props.min && value <= props.max) {
    submit(value)
    return
  }

  if (motionEnabled()) {
    stepper.value?.animate?.(
      [
        { translate: '0 0' },
        { translate: `${delta * 4}px 0` },
        { translate: `${-delta * 2}px 0` },
        { translate: '0 0' },
      ],
      { duration: 300, easing: 'ease-out' },
    )
  }
}

function edit(input) {
  const value = input.valueAsNumber
  // The parent owns the confirmed quantity, including when a cart request fails.
  input.value = props.modelValue
  if (Number.isSafeInteger(value)) {
    submit(Math.min(props.max, Math.max(props.min, value)))
  }
}

watch(
  () => props.modelValue,
  (value, previous) => {
    if (!reels.value || !motionEnabled()) {
      return
    }
    const oldDigits = String(previous)
      .padStart(digits.value.length, '0')
      .slice(-digits.value.length)
    reels.value.querySelectorAll('.strip').forEach((strip, index) => {
      const from = Number(oldDigits[index])
      const to = digits.value[index]
      if (to === from) {
        return
      }
      // The strip ends in a second zero so the units wheel travels forward from 9 to 0.
      const start = from === 0 && to === 9 && value < previous ? 10 : from
      const end = from === 9 && to === 0 && value > previous ? 10 : to
      strip.getAnimations?.().forEach((animation) => animation.cancel())
      strip.animate?.([{ transform: offset(start) }, { transform: offset(end) }], {
        duration: 420,
        easing: 'cubic-bezier(.25,1.35,.45,1)',
      })
    })
  },
  { flush: 'post' },
)
</script>

<style scoped>
.stepper {
  --height: 46px;
  --line: 1.5em;
  display: inline-flex;
  align-items: center;
  gap: 3px;
  box-sizing: border-box;
  height: var(--height);
  padding: 3px;
  border-radius: var(--radius-pill);
  background: var(--bg-subtle);
  color: var(--ink-primary);
}

.stepper.compact {
  --height: 38px;
}

.stepper button {
  display: grid;
  place-items: center;
  width: calc(var(--height) - 6px);
  height: calc(var(--height) - 6px);
  padding: 0;
  border: 0;
  border-radius: 50%;
  background: var(--bg-surface);
  color: var(--ink-primary);
  cursor: pointer;
  touch-action: manipulation;
  transition: scale 350ms var(--spring);
}

.stepper button:active {
  scale: 0.86;
}

.stepper button[aria-disabled='true'] {
  opacity: 0.45;
}

.quantity-field {
  position: relative;
  min-width: 28px;
  text-align: center;
  font-size: 16px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.02em;
}

.reels {
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}

.reel {
  width: 0.64em;
  height: var(--line);
  overflow: hidden;
  mask-image: linear-gradient(transparent, #000 22%, #000 78%, transparent);
}

.reel.leading {
  opacity: 0.35;
}

.strip {
  display: flex;
  flex-direction: column;
  line-height: var(--line);
}

.quantity-field input {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  min-width: 0;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--ink-primary);
  font: inherit;
  text-align: center;
  opacity: 0;
  appearance: textfield;
}

.quantity-field input:focus {
  opacity: 1;
}

.quantity-field:focus-within .reels {
  visibility: hidden;
}

.quantity-field input::-webkit-inner-spin-button {
  appearance: none;
}

@media (prefers-reduced-motion: reduce) {
  .stepper button {
    transition: none;
  }
}
</style>
