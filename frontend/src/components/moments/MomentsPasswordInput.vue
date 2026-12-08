<template>
  <div class="password">
    <div class="password-field" :class="{ disabled }">
      <input
        v-bind="$attrs"
        :id="inputId"
        :type="visible ? 'text' : 'password'"
        :value="modelValue"
        :disabled="disabled"
        :autocomplete="autocomplete || (showStrength ? 'new-password' : 'current-password')"
        :placeholder="placeholder"
        :aria-label="ariaLabel || placeholder"
        :aria-describedby="describedBy"
        spellcheck="false"
        @input="emit('update:modelValue', $event.target.value)"
        @blur="validate"
      />
      <button
        type="button"
        class="eye"
        :aria-controls="inputId"
        :aria-label="visible ? '隐藏密码' : '显示密码'"
        :aria-pressed="visible"
        :disabled="disabled"
        @click="toggleVisibility"
      >
        <span ref="lid"><AppIcon :name="visible ? 'eye' : 'eye-off'" :size="19" /></span>
      </button>
    </div>
    <template v-if="showStrength">
      <div class="strength-meter" :style="{ '--tone': tone }" aria-hidden="true">
        <i
          v-for="level in 4"
          :key="level"
          :class="{ filled: level <= score }"
          :style="{ '--delay': (level - 1) * 50 + 'ms' }"
        ></i>
      </div>
      <span :id="strengthId" class="strength-note" role="status">
        {{ modelValue ? '密码强度 · ' + grades[score] : '密码强度' }}
      </span>
    </template>
  </div>
</template>

<script setup>
import { computed, ref, useId } from 'vue'
import { useFormItem } from 'element-plus'
import AppIcon from '../ui/AppIcon.vue'
import { motionEnabled } from '../../utils/motion'

defineOptions({ inheritAttrs: false })
const props = defineProps({
  modelValue: { type: String, default: '' },
  id: String,
  autocomplete: String,
  disabled: Boolean,
  placeholder: { type: String, default: '密码' },
  ariaLabel: String,
  ariaDescribedby: String,
  showStrength: Boolean,
})
const emit = defineEmits(['update:modelValue'])
const { formItem } = useFormItem()
const generatedId = useId()
const inputId = computed(() => props.id || generatedId)
const strengthId = generatedId + '-strength'
const describedBy = computed(
  () =>
    [props.ariaDescribedby, props.showStrength ? strengthId : undefined]
      .filter(Boolean)
      .join(' ') || undefined,
)
const visible = ref(false)
const lid = ref(null)
const grades = ['太短', '较弱', '一般', '良好', '强']
const tones = ['--status-clay', '--status-clay', '--accent-amber', '--bg-espresso', '--status-sage']
const score = computed(() => {
  const text = props.modelValue
  if (text.length < 4) {
    return 0
  }
  const types = [/[a-z]/, /[A-Z]/, /\d/, /[^\w]/].filter((pattern) => pattern.test(text)).length
  const lengthPoints = text.length >= 8 ? 2 : 1
  return Math.min(4, Math.max(1, lengthPoints + types - 1))
})
const tone = computed(() => 'var(' + tones[score.value] + ')')

function validate() {
  formItem?.validate('blur').catch(() => {})
}

function toggleVisibility() {
  visible.value = !visible.value
  if (motionEnabled()) {
    lid.value?.animate?.([{ scale: '1 1' }, { scale: '1 0.1' }, { scale: '1 1' }], {
      duration: 260,
      easing: 'ease-in-out',
    })
  }
}
</script>

<style scoped>
.password {
  display: grid;
  gap: 6px;
  width: 100%;
}

.password-field {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 46px;
  padding: 0 6px 0 14px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-control);
  background: var(--bg-surface);
}

.password-field:focus-within {
  border-color: var(--bg-espresso);
  box-shadow: 0 0 0 2px var(--accent-amber-soft);
}

.password-field input {
  flex: 1;
  width: 100%;
  min-width: 0;
  height: 100%;
  padding: 0;
  border: 0;
  outline: none;
  background: transparent;
  color: var(--ink-primary);
  font: inherit;
  font-size: 15px;
}

.password-field input::placeholder {
  color: var(--ink-muted);
}

.password-field.disabled {
  opacity: 0.55;
}

.eye {
  display: grid;
  flex: 0 0 34px;
  place-items: center;
  height: 34px;
  padding: 0;
  border: 0;
  border-radius: var(--radius-control);
  background: transparent;
  color: var(--ink-secondary);
  cursor: pointer;
}

.eye span {
  display: flex;
}

.eye:hover {
  background: var(--bg-subtle);
}

.strength-meter {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 5px;
}

.strength-meter i {
  height: 5px;
  overflow: hidden;
  border-radius: var(--radius-pill);
  background: var(--rail-bg);
}

.strength-meter i::after {
  display: block;
  height: 100%;
  content: '';
  transform: scaleX(0);
  transform-origin: left;
  background: var(--tone);
  transition:
    transform 350ms var(--ease-out) var(--delay),
    background 300ms;
}

.strength-meter .filled::after {
  transform: scaleX(1);
}

.strength-note {
  color: var(--ink-secondary);
  font-size: 12px;
  line-height: 1.4;
}

@media (prefers-reduced-motion: reduce) {
  .strength-meter i::after {
    transition: none;
  }
}
</style>
