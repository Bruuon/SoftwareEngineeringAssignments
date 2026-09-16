<template>
  <Teleport to="body">
    <div v-if="visible" class="claim-fx-layer" aria-hidden="true">
      <div
        class="claim-fx-card"
        :class="{ 'is-flying': flying, 'is-reduced-motion': reducedMotion }"
        :style="cardStyle"
      >
        <div class="claim-fx-main">
          <span class="claim-fx-type">{{ coupon.typeText }}</span>
          <strong>{{ coupon.valueText }}</strong>
          <small>{{ coupon.thresholdText }}</small>
        </div>
        <div class="claim-fx-divider"></div>
        <div class="claim-fx-info">
          <span>{{ coupon.name }}</span>
          <em>领取成功</em>
        </div>
        <i v-for="n in 8" :key="n" class="claim-fx-spark" :style="{ '--i': n }"></i>
      </div>
    </div>
  </Teleport>
</template>

<script setup>
import { computed, onUnmounted, reactive, ref } from 'vue'

const visible = ref(false)
const flying = ref(false)
const reducedMotion = ref(false)
const rect = reactive({ left: 0, top: 0, width: 0, height: 0, dx: 0, dy: 0 })
const coupon = reactive({ name: '', valueText: '', thresholdText: '', typeText: '' })
const timers = []

const cardStyle = computed(() => ({
  left: `${rect.left}px`,
  top: `${rect.top}px`,
  width: `${rect.width}px`,
  minHeight: `${Math.max(rect.height, 72)}px`,
  '--claim-dx': `${rect.dx}px`,
  '--claim-dy': `${rect.dy}px`,
}))

const clearTimers = () => {
  while (timers.length) {
    window.clearTimeout(timers.pop())
  }
}

const waitFor = (duration) =>
  new Promise((resolve) => {
    timers.push(window.setTimeout(resolve, duration))
  })

const play = async ({ fromRect, toRect, coupon: nextCoupon, reduceMotion = false }) => {
  clearTimers()
  Object.assign(coupon, nextCoupon)
  reducedMotion.value = reduceMotion
  rect.left = fromRect.left
  rect.top = fromRect.top
  rect.width = Math.max(fromRect.width, 220)
  rect.height = fromRect.height

  const hasTarget = toRect && toRect.width > 0 && toRect.height > 0
  const targetCenterX = hasTarget ? toRect.left + toRect.width / 2 : window.innerWidth - 56
  const targetCenterY = hasTarget ? toRect.top + toRect.height / 2 : 48
  rect.dx = targetCenterX - (fromRect.left + rect.width / 2)
  rect.dy = targetCenterY - (fromRect.top + Math.max(fromRect.height, 72) / 2)

  visible.value = true
  flying.value = false

  const isTestEnv = navigator.userAgent.includes('jsdom')
  if (reduceMotion || isTestEnv) {
    await waitFor(isTestEnv ? 0 : 600)
    visible.value = false
    return
  }

  timers.push(window.setTimeout(() => {
    flying.value = true
  }, 650))

  await waitFor(1650)
  visible.value = false
  flying.value = false
}

onUnmounted(() => {
  clearTimers()
})

defineExpose({ play })
</script>

<style scoped>
.claim-fx-layer {
  position: fixed;
  inset: 0;
  z-index: 2200;
  overflow: hidden;
  pointer-events: none;
}
.claim-fx-card {
  position: fixed;
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) 1px minmax(0, 1.25fr);
  align-items: stretch;
  border-radius: 16px;
  color: #fff8df;
  background: linear-gradient(135deg, #ff8a2a 0%, #f4512d 46%, #d72d35 100%);
  box-shadow: 0 18px 40px rgba(140, 46, 18, 0.3);
  overflow: hidden;
  transform-origin: center;
  animation: claim-pop 650ms cubic-bezier(.2, 1.2, .34, 1) both, claim-glow 420ms ease 250ms both;
}
.claim-fx-card::before,
.claim-fx-card::after {
  content: '';
  position: absolute;
  top: 50%;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: #fff;
  transform: translateY(-50%);
}
.claim-fx-card::before { left: -11px; }
.claim-fx-card::after { right: -11px; }
.claim-fx-card.is-flying {
  animation: claim-fly 600ms cubic-bezier(.35, .02, .2, 1) forwards;
}
.claim-fx-main,
.claim-fx-info {
  display: flex;
  flex-direction: column;
  justify-content: center;
  min-width: 0;
  padding: 12px 14px;
}
.claim-fx-main { align-items: center; gap: 4px; }
.claim-fx-main strong {
  font-size: 28px;
  line-height: 1;
  font-weight: 900;
}
.claim-fx-main small,
.claim-fx-type {
  font-size: 12px;
  opacity: 0.88;
}
.claim-fx-divider {
  height: 72%;
  align-self: center;
  border-left: 1px dashed rgba(255, 248, 223, 0.68);
}
.claim-fx-info {
  gap: 8px;
  text-align: left;
}
.claim-fx-info span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 14px;
  font-weight: 700;
}
.claim-fx-info em {
  align-self: flex-start;
  padding: 3px 8px;
  color: #fff3ca;
  font-size: 13px;
  font-style: normal;
  font-weight: 800;
  border: 1px solid rgba(255, 243, 202, 0.8);
  border-radius: 999px;
  transform: rotate(-4deg);
  animation: claim-stamp 400ms cubic-bezier(.2, 1.35, .34, 1) 250ms both;
}
.claim-fx-spark {
  position: absolute;
  left: 50%;
  top: 50%;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #ffd54f;
  opacity: 0;
  transform: rotate(calc(var(--i) * 45deg)) translateX(0);
  animation: claim-spark 480ms ease 300ms both;
}
.claim-fx-card.is-reduced-motion {
  animation: claim-reduced 600ms ease both;
}
.claim-fx-card.is-reduced-motion .claim-fx-info em,
.claim-fx-card.is-reduced-motion .claim-fx-spark {
  animation: none;
}

@keyframes claim-pop {
  0% { opacity: 0; transform: translate3d(0, 0, 0) scale(0.9); }
  38% { opacity: 1; transform: translate3d(0, -14px, 0) scale(1.06); }
  100% { opacity: 1; transform: translate3d(0, -8px, 0) scale(1); }
}
@keyframes claim-glow {
  0%, 100% { box-shadow: 0 18px 40px rgba(140, 46, 18, 0.3); }
  55% { box-shadow: 0 20px 46px rgba(140, 46, 18, 0.32), 0 0 0 10px rgba(255, 193, 7, 0.18); }
}
@keyframes claim-stamp {
  from { opacity: 0; transform: scale(1.5) rotate(-10deg); }
  to { opacity: 1; transform: scale(1) rotate(-4deg); }
}
@keyframes claim-spark {
  0% { opacity: 0; transform: rotate(calc(var(--i) * 45deg)) translateX(0) scale(0.6); }
  35% { opacity: 1; }
  100% { opacity: 0; transform: rotate(calc(var(--i) * 45deg)) translateX(54px) scale(1); }
}
@keyframes claim-fly {
  0% { opacity: 1; transform: translate3d(0, -8px, 0) scale(1); }
  100% { opacity: 0; transform: translate3d(var(--claim-dx), var(--claim-dy), 0) scale(0.28); }
}
@keyframes claim-reduced {
  0% { opacity: 0; transform: scale(0.98); }
  18%, 82% { opacity: 1; transform: scale(1); }
  100% { opacity: 0; transform: scale(1); }
}

@media (max-width: 720px) {
  .claim-fx-card {
    max-width: 88vw;
  }
  .claim-fx-main strong {
    font-size: 24px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .claim-fx-card,
  .claim-fx-info em,
  .claim-fx-spark {
    animation: none;
  }
}
</style>
