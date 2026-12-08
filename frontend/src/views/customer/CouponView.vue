<template>
  <div class="customer-page coupon-page">
    <div class="header">
      <div>
        <span class="eyebrow">COUPONS</span>
        <h1>我的红包</h1>
      </div>
    </div>

    <section class="panel claim-card">
      <h2>领券中心</h2>
      <div v-if="claimError" class="state error">{{ claimError }}</div>
      <el-empty v-if="templates.length === 0" description="暂无可领红包">
        <template #image><AppIcon name="ticket" :size="30" /></template>
      </el-empty>
      <div v-else class="coupon-list">
        <div
          v-for="t in templates"
          :key="t.id"
          class="coupon-item"
          :class="{ 'is-claiming': isClaiming(t.id) }"
        >
          <div class="coupon-value">
            <strong>{{ claimAnimationCoupon(t).valueText }}</strong>
            <span>{{ thresholdText(fenToYuan(t.threshold)) }}</span>
          </div>
          <div class="coupon-info">
            <h3>{{ t.name }}</h3>
            <p class="meta">{{ typeText(t.type) }} · 剩余 {{ t.remainingStock }} 张</p>
          </div>
          <el-button
            type="primary"
            native-type="button"
            :loading="isClaiming(t.id)"
            :disabled="isClaiming(t.id) || !canClaimTemplate(t)"
            :class="{ 'claim-pressing': isClaiming(t.id) }"
            @click="handleClaim(t, $event)"
          >
            {{ claimButtonText(t) }}
          </el-button>
        </div>
      </div>
    </section>

    <section class="panel">
      <div class="section-head">
        <h2>我的红包</h2>
        <div class="coupon-tabs" role="radiogroup" aria-label="红包状态">
          <label v-for="option in couponTabs" :key="option.value">
            <input v-model="tab" type="radio" name="coupon-status" :value="option.value" />
            <span>{{ option.label }}</span>
          </label>
        </div>
      </div>

      <div v-if="loading" class="state">加载中</div>
      <div v-else-if="loadError" class="state error">{{ loadError }}</div>
      <el-empty v-else-if="coupons.length === 0" description="暂无红包">
        <template #image><AppIcon name="ticket" :size="30" /></template>
      </el-empty>
      <div v-else class="coupon-list">
        <div
          v-for="c in coupons"
          :key="c.code"
          class="coupon-item"
          :class="[
            c.displayStatus,
            { 'is-inflating': isInflating(c.code), 'inflate-success': successCode === c.code },
          ]"
        >
          <div class="coupon-value">
            <strong v-if="c.type === 3">{{ c.discountRate }} 折</strong>
            <strong v-else-if="c.type === 5">免配送费</strong>
            <strong v-else>￥{{ displayFaceValue(c) }}</strong>
            <span>{{ thresholdText(formatMoney(c.threshold)) }}</span>
          </div>
          <div class="coupon-info">
            <h3>{{ c.templateName }}</h3>
            <p class="meta">有效期至 {{ formatTime(c.validTo) }}</p>
            <div v-if="c.code" class="coupon-code meta">
              <span>{{ c.code }}</span>
              <MomentsCopyButton :text="c.code" label="复制券码" />
            </div>
            <p v-if="c.inflatable" class="meta">
              已膨胀 {{ c.inflateCount || 0 }}/{{ c.inflateTimes }} 次，上限 ￥{{
                formatMoney(c.inflateMax)
              }}
            </p>
            <p v-if="inflateResult && inflateResult.code === c.code" class="ok">
              膨胀成功：￥{{ formatMoney(inflateResult.before) }} → ￥{{
                formatMoney(inflateResult.after)
              }}
              <span v-if="inflateResult.reachedMax">（已达上限）</span>
            </p>
            <p v-if="inflateError && inflateError.code === c.code" class="error">
              {{ inflateError.message }}
            </p>
          </div>
          <div class="coupon-actions">
            <el-tag>{{ statusText(c.displayStatus) }}</el-tag>
            <template v-if="canInflate(c)">
              <el-button
                v-if="c.inflateMode !== 2"
                native-type="button"
                :class="{ 'pulse-button': isInflating(c.code) }"
                :disabled="isInflating(c.code)"
                @click="handleInflate(c)"
              >
                {{ isInflating(c.code) ? '膨胀中…' : '膨胀' }}
              </el-button>
              <el-button
                v-for="(_, taskType) in c.inflateTaskRules || {}"
                v-else
                :key="taskType"
                native-type="button"
                :class="{ 'pulse-button': isInflating(c.code) }"
                :disabled="isInflating(c.code)"
                @click="handleInflate(c, taskType)"
              >
                {{ isInflating(c.code) ? '膨胀中…' : `${taskText(taskType)}膨胀` }}
              </el-button>
            </template>
          </div>
          <span v-if="deltaBadge.code === c.code" class="inflate-delta"
            >+ ￥{{ formatMoney(deltaBadge.delta) }}</span
          >
        </div>
      </div>
    </section>

    <Teleport to="body">
      <div
        v-if="inflateOverlay.visible"
        class="inflate-overlay"
        :class="{ 'is-reduced-motion': reduceMotion }"
        role="status"
        aria-live="polite"
      >
        <div class="inflate-stage-card">
          <div class="stage-ribbon">红包膨胀</div>
          <div class="stage-title">{{ inflateOverlay.phaseText }}</div>
          <div class="stage-ticket">
            <div class="ticket-main">
              <span>红包金额</span>
              <strong>￥{{ formatMoney(inflateOverlay.amount) }}</strong>
            </div>
            <div class="ticket-divider"></div>
            <div class="ticket-side">
              <span>原金额</span>
              <strong>￥{{ formatMoney(inflateOverlay.before) }}</strong>
              <em v-if="inflateOverlay.showDelta">+￥{{ formatMoney(inflateOverlay.delta) }}</em>
            </div>
          </div>
          <div v-if="inflateOverlay.meta" class="stage-meta">{{ inflateOverlay.meta }}</div>
        </div>
      </div>
    </Teleport>
    <CouponClaimAnimation ref="claimAnimationRef" />
  </div>
</template>

<script setup>
import AppIcon from '../../components/ui/AppIcon.vue'
import { onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import confetti from 'canvas-confetti'
import { ElMessage } from 'element-plus'
import CouponClaimAnimation from '../../components/CouponClaimAnimation.vue'
import { claimCoupon, getClaimableTemplates, getMyCoupons, inflateCoupon } from '../../api/coupon'
import { fenToYuan, newRequestId } from '../../utils/coupon'

import MomentsCopyButton from '../../components/moments/MomentsCopyButton.vue'
import './customer.css'

const couponTabs = [
  { value: 'unused', label: '未使用' },
  { value: 'used', label: '已使用' },
  { value: 'expired', label: '已过期' },
]
const tab = ref('unused')
const coupons = ref([])
const templates = ref([])
const loading = ref(false)
const loadError = ref('')
const claimError = ref('')
const claimingById = reactive({})
const inflatingByCode = reactive({})
const inflateResult = ref(null)
const inflateError = ref(null)
const animatedValues = reactive({})
const deltaBadge = ref({ code: '', delta: 0 })
const successCode = ref('')
const animationFrame = ref(0)
const successTimer = ref(0)
const deltaTimer = ref(0)
const reduceMotion = ref(false)
const inflateOverlay = reactive({
  visible: false,
  before: 0,
  amount: 0,
  after: 0,
  delta: 0,
  meta: '',
  phaseText: '红包膨胀成功',
  showDelta: false,
})
const overlayTimers = []

// 后端 CouponVO.status 是整数（1 未使用 / 3 已使用 / 4 已过期），页面按字符串状态渲染
const STATUS_NAMES = { 1: 'unused', 2: 'unused', 3: 'used', 4: 'expired' }
const withDisplayStatus = (c) => ({ ...c, displayStatus: STATUS_NAMES[c.status] || tab.value })

const loadCoupons = async () => {
  loading.value = true
  loadError.value = ''
  try {
    coupons.value = ((await getMyCoupons(tab.value)) || []).map(withDisplayStatus)
  } catch (error) {
    loadError.value = error?.message || '红包加载失败'
    coupons.value = []
  } finally {
    loading.value = false
  }
}

const loadTemplates = async () => {
  try {
    templates.value = (await getClaimableTemplates()) || []
  } catch (error) {
    claimError.value = error?.message || '领券中心加载失败'
    templates.value = []
  }
}

const claimAnimationRef = ref(null)

const handleClaim = async (template, event) => {
  if (isClaiming(template.id) || !canClaimTemplate(template)) {
    return
  }
  claimError.value = ''
  claimingById[template.id] = true
  const cardEl = event?.currentTarget?.closest?.('.coupon-item')
  try {
    const result = await claimCoupon(template.id, newRequestId())
    applyClaimResult(template, result)
    await playClaimAnimation(template, cardEl)
    tab.value = 'unused'
    ElMessage.success('领取成功，已放入我的红包')
  } catch (error) {
    claimError.value = error?.message || '领取失败'
    ElMessage.error(claimError.value)
  } finally {
    claimingById[template.id] = false
  }
}

const isClaiming = (id) => Boolean(claimingById[id])
const claimButtonText = (template) => {
  if (isClaiming(template.id)) {
    return '领取中…'
  }
  if (isClaimLimitReached(template)) {
    return '已领取'
  }
  if (template.claimable === false) {
    return template.unavailableReason || '不可领取'
  }
  return '领取'
}

const applyClaimResult = (template, result) => {
  template.remainingStock = Math.max(0, Number(template.remainingStock || 0) - 1)
  template.claimedCount = Number(template.claimedCount || 0) + 1
  if (result?.templateId && Number(result.templateId) !== Number(template.id)) {
    template.claimedCount = Number(template.claimedCount || 0)
  }
  const limit = claimLimit(template)
  template.claimable = template.claimedCount < limit
  template.unavailableReason = template.claimable ? null : '已达领取上限'
  if (
    result?.code &&
    tab.value === 'unused' &&
    !coupons.value.some((coupon) => coupon.code === result.code)
  ) {
    coupons.value = [withDisplayStatus(result), ...coupons.value]
  }
}

const canClaimTemplate = (template) =>
  template.claimable !== false && !isClaimLimitReached(template)
const isClaimLimitReached = (template) => Number(template.claimedCount || 0) >= claimLimit(template)
const claimLimit = (template) => Number(template.claimLimit ?? template.perUserLimit ?? 1)

const playClaimAnimation = async (template, cardEl) => {
  const fromRect = cardEl?.getBoundingClientRect?.()
  if (!fromRect || reduceMotion.value) {
    await claimAnimationRef.value?.play({
      fromRect: fallbackClaimRect(),
      toRect: findCouponNavRect(),
      coupon: claimAnimationCoupon(template),
      reduceMotion: reduceMotion.value,
    })
    pulseCouponNav()
    return
  }

  await claimAnimationRef.value?.play({
    fromRect,
    toRect: findCouponNavRect(),
    coupon: claimAnimationCoupon(template),
    reduceMotion: false,
  })
  pulseCouponNav()
}

const claimAnimationCoupon = (template) => ({
  name: template.name || '',
  valueText:
    template.type === 5
      ? '免配送费'
      : template.type === 3
        ? `${template.discountRate} 折`
        : `￥${fenToYuan(template.faceValue)}`,
  thresholdText: thresholdText(fenToYuan(template.threshold)),
  typeText: typeText(template.type),
})

const fallbackClaimRect = () => ({
  left: window.innerWidth / 2 - 120,
  top: window.innerHeight / 2 - 40,
  width: 240,
  height: 80,
})

const findCouponNavRect = () => {
  const target = document.querySelector('a[href="/customer/coupons"]')
  const rect = target?.getBoundingClientRect?.()
  if (
    !rect ||
    rect.bottom < 0 ||
    rect.top > window.innerHeight ||
    rect.right < 0 ||
    rect.left > window.innerWidth
  ) {
    return null
  }
  return rect
}

const pulseCouponNav = () => {
  const target = document.querySelector('a[href="/customer/coupons"]')
  if (!target?.animate) {
    return
  }
  target.animate(
    [{ transform: 'scale(1)' }, { transform: 'scale(1.08)' }, { transform: 'scale(1)' }],
    { duration: reduceMotion.value ? 1 : 360, easing: 'ease-out' },
  )
}

const handleInflate = async (coupon, taskType) => {
  if (isInflating(coupon.code)) {
    return
  }
  inflateResult.value = null
  inflateError.value = null
  inflatingByCode[coupon.code] = true
  try {
    const result = taskType
      ? await inflateCoupon(coupon.code, newRequestId(), taskType)
      : await inflateCoupon(coupon.code, newRequestId())
    inflateResult.value = { ...result, code: coupon.code }
    await playInflateSuccess(coupon, result)
    applyInflateResult(coupon, result)
  } catch (error) {
    inflateError.value = { code: coupon.code, message: error?.message || '膨胀失败' }
  } finally {
    inflatingByCode[coupon.code] = false
  }
}

const isInflating = (code) => Boolean(inflatingByCode[code])

const canInflate = (c) =>
  c.displayStatus === 'unused' && c.inflatable && (c.inflateCount || 0) < (c.inflateTimes || 0)

const formatMoney = (value) => Number(value || 0).toFixed(2)
const displayFaceValue = (coupon) => formatMoney(animatedValues[coupon.code] ?? coupon.faceValue)
const formatTime = (value) =>
  String(value || '')
    .replace('T', ' ')
    .slice(0, 16)
const thresholdText = (yuan) => (Number(yuan) > 0 ? `满 ${yuan} 可用` : '无门槛')
const typeText = (type) =>
  ({ 1: '无门槛券', 2: '满减券', 3: '折扣券', 4: '品类券', 5: '免配送费券' })[type] || '红包'
const statusText = (status) =>
  ({ unused: '未使用', used: '已使用', expired: '已过期' })[status] || status
const taskText = (taskType) =>
  ({ BROWSE_SHOPS: '逛店', SHARE: '分享', ORDER: '下单' })[taskType] || taskType

const playInflateSuccess = async (coupon, result) => {
  const before = Number(result?.before ?? coupon.faceValue ?? 0)
  const after = Number(result?.after ?? coupon.faceValue ?? 0)
  const delta = Number(result?.delta ?? Math.max(0, after - before))

  clearVisualTimers()
  inflateOverlay.visible = true
  inflateOverlay.before = before
  inflateOverlay.amount = before
  inflateOverlay.after = after
  inflateOverlay.delta = delta
  inflateOverlay.meta = overlayMeta(coupon, result)
  inflateOverlay.phaseText = reduceMotion.value ? '膨胀成功' : '红包膨胀成功'
  inflateOverlay.showDelta = false
  successCode.value = coupon.code

  if (reduceMotion.value) {
    animatedValues[coupon.code] = after
    inflateOverlay.amount = after
    inflateOverlay.showDelta = true
    ElMessage.success(`膨胀成功，红包已增至 ￥${formatMoney(after)}`)
    await waitFor(1000)
    inflateOverlay.visible = false
    successCode.value = ''
    return
  }

  overlayTimers.push(
    window.setTimeout(() => {
      inflateOverlay.phaseText = '膨胀中'
    }, 950),
  )

  overlayTimers.push(
    window.setTimeout(() => {
      animateAmount(coupon.code, before, after, 850, (value) => {
        inflateOverlay.amount = value
      })
    }, 950),
  )

  overlayTimers.push(
    window.setTimeout(() => {
      inflateOverlay.amount = after
      inflateOverlay.showDelta = true
      deltaBadge.value = { code: coupon.code, delta }
    }, 1800),
  )

  overlayTimers.push(
    window.setTimeout(() => {
      inflateOverlay.phaseText = '膨胀成功'
      launchConfetti()
    }, 1850),
  )

  ElMessage.success(`膨胀成功，红包已增至 ￥${formatMoney(after)}`)

  deltaTimer.value = window.setTimeout(() => {
    deltaBadge.value = { code: '', delta: 0 }
  }, 2800)
  successTimer.value = window.setTimeout(() => {
    successCode.value = ''
    inflateOverlay.visible = false
  }, 2800)

  await waitFor(2800)
}

const applyInflateResult = (coupon, result) => {
  const after = Number(result?.after ?? coupon.faceValue ?? 0)
  const remainingTimes = Number(result?.remainingTimes)
  coupon.faceValue = after
  animatedValues[coupon.code] = after
  if (Number.isFinite(remainingTimes) && Number(coupon.inflateTimes) >= 0) {
    coupon.inflateCount = Math.max(0, Number(coupon.inflateTimes) - remainingTimes)
  } else {
    coupon.inflateCount = Number(coupon.inflateCount || 0) + 1
  }
  if (result?.reachedMax || remainingTimes <= 0) {
    coupon.inflatable = false
  }
}

const overlayMeta = (coupon, result) => {
  const parts = []
  if (Number.isFinite(Number(result?.remainingTimes))) {
    parts.push(`剩余膨胀次数 ${result.remainingTimes} 次`)
  }
  if (coupon.validTo) {
    parts.push(`有效期至 ${formatTime(coupon.validTo)}`)
  }
  return parts.join(' · ')
}

const animateAmount = (code, from, to, duration, onValue) => {
  cancelAmountAnimation()
  const start = performance.now()
  const step = (now) => {
    const progress = Math.min(1, (now - start) / duration)
    const eased = 1 - Math.pow(1 - progress, 3)
    const value = from + (to - from) * eased
    animatedValues[code] = value
    if (onValue) {
      onValue(value)
    }
    if (progress < 1) {
      animationFrame.value = requestAnimationFrame(step)
    } else {
      animatedValues[code] = to
      if (onValue) {
        onValue(to)
      }
    }
  }
  animatedValues[code] = from
  if (onValue) {
    onValue(from)
  }
  animationFrame.value = requestAnimationFrame(step)
}

const cancelAmountAnimation = () => {
  if (animationFrame.value) {
    cancelAnimationFrame(animationFrame.value)
    animationFrame.value = 0
  }
}

const clearVisualTimers = () => {
  cancelAmountAnimation()
  if (successTimer.value) {
    window.clearTimeout(successTimer.value)
  }
  if (deltaTimer.value) {
    window.clearTimeout(deltaTimer.value)
  }
  while (overlayTimers.length) {
    window.clearTimeout(overlayTimers.pop())
  }
}

const launchConfetti = () => {
  try {
    if (navigator.userAgent.includes('jsdom')) {
      return
    }
    confetti({
      particleCount: 22,
      spread: 70,
      startVelocity: 28,
      origin: { x: 0.42, y: 0.58 },
      colors: ['#F5A524', '#F2ECE4', '#968C85'],
      disableForReducedMotion: true,
    })
    confetti({
      particleCount: 16,
      spread: 62,
      startVelocity: 24,
      origin: { x: 0.58, y: 0.58 },
      colors: ['#F5A524', '#F2ECE4', '#968C85'],
      disableForReducedMotion: true,
    })
  } catch {
    // 彩纸效果失败不影响红包膨胀结果展示。
  }
}

const waitFor = (duration) =>
  new Promise((resolve) => {
    overlayTimers.push(window.setTimeout(resolve, duration))
  })

watch(tab, loadCoupons)

onMounted(() => {
  reduceMotion.value = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches || false
  loadCoupons()
  loadTemplates()
})

onUnmounted(() => {
  clearVisualTimers()
})
</script>

<style scoped>
.coupon-page {
  display: grid;
  gap: 20px;
}

.coupon-page .header {
  margin-bottom: 0;
}

.claim-card h2 {
  margin-bottom: 16px;
}

.coupon-tabs {
  display: flex;
  padding: 3px;
  border-radius: 12px;
  background: var(--rail-bg);
}

.coupon-tabs label {
  position: relative;
  cursor: pointer;
}

.coupon-tabs input {
  position: absolute;
  opacity: 0;
}

.coupon-tabs span {
  display: inline-block;
  padding: 6px 11px;
  border-radius: 9px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.coupon-tabs input:checked + span {
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
  color: var(--ink-primary);
}

.coupon-tabs input:focus-visible + span {
  outline: 2px solid var(--bg-espresso);
}

.coupon-list {
  display: grid;
  gap: 14px;
}

.coupon-item {
  position: relative;
  display: grid;
  align-items: center;
  grid-template-columns: minmax(96px, auto) minmax(0, 1fr) auto;
  gap: 16px;
  padding: 16px;
  border: 1px dashed rgba(234, 88, 43, 0.35);
  border-radius: 14px;
  background: #FFF9F0;
}

.coupon-item.used,
.coupon-item.expired {
  background: var(--bg-canvas);
  border-color: var(--border-strong);
}

.coupon-item.used .coupon-value strong,
.coupon-item.expired .coupon-value strong {
  color: var(--ink-secondary);
}

.coupon-value {
  display: grid;
  gap: 4px;
  align-content: center;
  min-height: 62px;
  padding-right: 16px;
  border-right: 1px dashed var(--border-strong);
  color: var(--ink-secondary);
  font-size: 12px;
  text-align: center;
}

.coupon-value strong {
  color: var(--accent-terracotta);
  font-size: 24px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.02em;
}

.coupon-info h3 {
  margin-bottom: 4px;
}

.coupon-code,
.coupon-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.coupon-code span {
  overflow-wrap: anywhere;
}

.coupon-actions {
  justify-content: flex-end;
}

.inflate-delta {
  position: absolute;
  right: 16px;
  bottom: 4px;
  color: var(--status-sage);
  font-weight: 700;
}

.inflate-overlay {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: grid;
  place-items: center;
  padding: 20px;
  background: rgba(31, 26, 23, 0.48);
}

.inflate-stage-card {
  width: min(390px, 100%);
  padding: 24px;
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-float);
  text-align: center;
  animation: appear 380ms var(--spring);
}

.stage-ribbon {
  color: var(--ink-muted);
  font-size: 13px;
}

.stage-title {
  margin: 5px 0 18px;
  color: var(--ink-primary);
  font-size: 26px;
  font-weight: 700;
}

.stage-ticket {
  display: grid;
  grid-template-columns: minmax(0, 1.4fr) 1px minmax(0, 1fr);
  padding: 18px 10px;
  border: 1px dashed rgba(234, 88, 43, 0.35);
  border-radius: 14px;
  background: #FFF9F0;
}

.ticket-main,
.ticket-side {
  display: grid;
  align-content: center;
  justify-items: center;
  gap: 4px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.ticket-main strong {
  color: var(--accent-terracotta);
  font-size: 36px;
}

.ticket-side em {
  color: var(--status-sage);
  font-style: normal;
}

.ticket-divider {
  border-left: 1px dashed var(--border-strong);
}

.stage-meta {
  margin-top: 12px;
  color: var(--ink-secondary);
  font-size: 13px;
}

@keyframes appear {
  from {
    opacity: 0;
    transform: translateY(10px) scale(0.96);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

@media (max-width: 620px) {
  .coupon-item {
    grid-template-columns: auto minmax(0, 1fr);
    gap: 12px;
  }

  .coupon-item > button,
  .coupon-actions {
    grid-column: 2;
    justify-self: start;
  }

  .coupon-value {
    padding-right: 10px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .inflate-stage-card {
    animation: none;
  }
}
</style>
