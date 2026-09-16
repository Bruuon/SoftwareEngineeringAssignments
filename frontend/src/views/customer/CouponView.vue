<template>
  <div class="page">
    <div class="header">
      <div>
        <h1>我的红包</h1>
        <p>领取、膨胀、下单时抵扣</p>
      </div>
    </div>

    <el-card class="claim-card">
      <h2>领券中心</h2>
      <div v-if="claimError" class="state error">{{ claimError }}</div>
      <el-empty v-if="templates.length === 0" description="暂无可领红包" />
      <div v-else class="coupon-list">
        <div v-for="t in templates" :key="t.id" class="coupon-item" :class="{ 'is-claiming': isClaiming(t.id) }">
          <div class="coupon-value">
            <strong>￥{{ fenToYuan(t.faceValue) }}</strong>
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
    </el-card>

    <el-card>
      <div class="section-head">
        <h2>我的红包</h2>
        <el-radio-group v-model="tab">
          <el-radio-button v-model="tab" label="unused">未使用</el-radio-button>
          <el-radio-button v-model="tab" label="used">已使用</el-radio-button>
          <el-radio-button v-model="tab" label="expired">已过期</el-radio-button>
        </el-radio-group>
      </div>

      <div v-if="loading" class="state">加载中</div>
      <div v-else-if="loadError" class="state error">{{ loadError }}</div>
      <el-empty v-else-if="coupons.length === 0" description="暂无红包" />
      <div v-else class="coupon-list">
        <div
          v-for="c in coupons"
          :key="c.code"
          class="coupon-item"
          :class="[c.displayStatus, { 'is-inflating': isInflating(c.code), 'inflate-success': successCode === c.code }]"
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
            <p v-if="c.inflatable" class="meta">
              已膨胀 {{ c.inflateCount || 0 }}/{{ c.inflateTimes }} 次，上限 ￥{{ formatMoney(c.inflateMax) }}
            </p>
            <p v-if="inflateResult && inflateResult.code === c.code" class="ok">
              膨胀成功：￥{{ formatMoney(inflateResult.before) }} → ￥{{ formatMoney(inflateResult.after) }}
              <span v-if="inflateResult.reachedMax">（已达上限）</span>
            </p>
            <p v-if="inflateError && inflateError.code === c.code" class="error">{{ inflateError.message }}</p>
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
          <span v-if="deltaBadge.code === c.code" class="inflate-delta">+ ￥{{ formatMoney(deltaBadge.delta) }}</span>
        </div>
      </div>
    </el-card>

    <Teleport to="body">
      <div
        v-if="inflateOverlay.visible"
        class="inflate-overlay"
        :class="{ 'is-reduced-motion': reduceMotion }"
        role="status"
        aria-live="polite"
      >
        <div class="inflate-stage-card">
          <div class="stage-ribbon">神券膨胀</div>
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
import { onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import confetti from 'canvas-confetti'
import { ElMessage } from 'element-plus'
import CouponClaimAnimation from '../../components/CouponClaimAnimation.vue'
import {
  claimCoupon,
  getClaimableTemplates,
  getMyCoupons,
  inflateCoupon,
} from '../../api/coupon'
import { fenToYuan, newRequestId } from '../../utils/coupon'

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
  if (isClaiming(template.id) || !canClaimTemplate(template)) return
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
  if (isClaiming(template.id)) return '领取中…'
  if (isClaimLimitReached(template)) return '已领取'
  if (template.claimable === false) return template.unavailableReason || '不可领取'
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
  if (result?.code && tab.value === 'unused' && !coupons.value.some((coupon) => coupon.code === result.code)) {
    coupons.value = [withDisplayStatus(result), ...coupons.value]
  }
}

const canClaimTemplate = (template) => template.claimable !== false && !isClaimLimitReached(template)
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
  valueText: template.type === 5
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
  if (!rect || rect.bottom < 0 || rect.top > window.innerHeight || rect.right < 0 || rect.left > window.innerWidth) {
    return null
  }
  return rect
}

const pulseCouponNav = () => {
  const target = document.querySelector('a[href="/customer/coupons"]')
  if (!target?.animate) return
  target.animate(
    [
      { transform: 'scale(1)' },
      { transform: 'scale(1.08)' },
      { transform: 'scale(1)' },
    ],
    { duration: reduceMotion.value ? 1 : 360, easing: 'ease-out' },
  )
}

const handleInflate = async (coupon, taskType) => {
  if (isInflating(coupon.code)) return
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
const formatTime = (value) => String(value || '').replace('T', ' ').slice(0, 16)
const thresholdText = (yuan) => (Number(yuan) > 0 ? `满 ${yuan} 可用` : '无门槛')
const typeText = (type) => ({ 1: '无门槛券', 2: '满减券', 3: '折扣券', 4: '品类券', 5: '免配送费券' }[type] || '红包')
const statusText = (status) => ({ unused: '未使用', used: '已使用', expired: '已过期' }[status] || status)
const taskText = (taskType) => ({ BROWSE_SHOPS: '逛店', SHARE: '分享', ORDER: '下单' }[taskType] || taskType)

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

  overlayTimers.push(window.setTimeout(() => {
    inflateOverlay.phaseText = '膨胀中'
  }, 950))

  overlayTimers.push(window.setTimeout(() => {
    animateAmount(coupon.code, before, after, 850, (value) => {
      inflateOverlay.amount = value
    })
  }, 950))

  overlayTimers.push(window.setTimeout(() => {
    inflateOverlay.amount = after
    inflateOverlay.showDelta = true
    deltaBadge.value = { code: coupon.code, delta }
  }, 1800))

  overlayTimers.push(window.setTimeout(() => {
    inflateOverlay.phaseText = '膨胀成功'
    launchConfetti()
  }, 1850))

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
    if (onValue) onValue(value)
    if (progress < 1) {
      animationFrame.value = requestAnimationFrame(step)
    } else {
      animatedValues[code] = to
      if (onValue) onValue(to)
    }
  }
  animatedValues[code] = from
  if (onValue) onValue(from)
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
  if (successTimer.value) window.clearTimeout(successTimer.value)
  if (deltaTimer.value) window.clearTimeout(deltaTimer.value)
  while (overlayTimers.length) {
    window.clearTimeout(overlayTimers.pop())
  }
}

const launchConfetti = () => {
  try {
    if (navigator.userAgent.includes('jsdom')) return
    confetti({
      particleCount: 60,
      spread: 70,
      startVelocity: 28,
      origin: { x: 0.42, y: 0.58 },
      colors: ['#ffb300', '#ff7043', '#ff5252'],
      disableForReducedMotion: true,
    })
    confetti({
      particleCount: 42,
      spread: 62,
      startVelocity: 24,
      origin: { x: 0.58, y: 0.58 },
      colors: ['#ffb300', '#ff7043', '#ff5252'],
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
.page { display: flex; flex-direction: column; gap: 16px; }
.header h1 { margin: 0 0 4px; font-size: 22px; }
.header p { margin: 0; color: #909399; }
.claim-card h2, .section-head h2 { margin: 0 0 12px; font-size: 16px; }
.section-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.coupon-list { display: flex; flex-direction: column; gap: 12px; }
.coupon-item {
  position: relative;
  display: flex; align-items: center; gap: 16px;
  padding: 12px 16px; border: 1px solid #ebeef5; border-radius: 8px; background: #fff;
  transition: border-color 0.2s ease, box-shadow 0.2s ease, transform 0.2s ease;
}
.coupon-item.is-inflating { border-color: #ffd180; }
.coupon-item.is-claiming { border-color: #ffc928; }
.coupon-item.inflate-success {
  animation: coupon-pop 900ms ease;
  box-shadow: 0 10px 28px rgba(255, 179, 0, 0.24), 0 0 0 1px rgba(255, 179, 0, 0.3);
}
.coupon-item.used, .coupon-item.expired { opacity: 0.6; }
.coupon-value { min-width: 110px; text-align: center; color: #f56c6c; }
.coupon-value strong { display: block; font-size: 22px; }
.coupon-value span { font-size: 12px; color: #909399; }
.coupon-info { flex: 1; }
.coupon-info h3 { margin: 0 0 4px; font-size: 15px; }
.coupon-actions { display: flex; flex-direction: column; align-items: flex-end; gap: 6px; }
.claim-pressing { animation: claim-press 120ms ease-out 1; }
.pulse-button { animation: pulse-soft 900ms ease-in-out infinite; }
.inflate-delta {
  position: absolute;
  right: 112px;
  bottom: 10px;
  z-index: 1;
  color: #ff7043;
  font-weight: 700;
  font-size: 13px;
  pointer-events: none;
  animation: delta-float 1200ms ease forwards;
}
.meta { margin: 0; color: #909399; font-size: 12px; }
.ok { margin: 4px 0 0; color: #67c23a; font-size: 13px; }
.error { color: #f56c6c; }
.state { padding: 12px 0; color: #909399; }
.state.error { color: #f56c6c; }
.inflate-overlay {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: rgba(20, 18, 16, 0.58);
  pointer-events: auto;
  animation: overlay-fade-in 200ms ease forwards, overlay-fade-out 380ms ease 2420ms forwards;
}
.inflate-stage-card {
  position: relative;
  width: min(420px, 86vw);
  padding: 22px 18px 18px;
  color: #fff;
  text-align: center;
  border-radius: 22px;
  background:
    radial-gradient(circle at 50% 50%, rgba(255, 213, 79, 0.42) 0 22%, transparent 48%),
    linear-gradient(145deg, #ff7a2f 0%, #f23d2f 48%, #d91f2f 100%);
  box-shadow: 0 26px 70px rgba(89, 34, 12, 0.38), 0 0 0 1px rgba(255, 236, 179, 0.22) inset;
  overflow: hidden;
  transform-origin: 50% 78%;
  animation:
    ticket-rise 750ms cubic-bezier(.2, 1.35, .32, 1) 200ms both,
    ticket-breathe 300ms ease-in-out 650ms 1,
    ticket-shake 360ms ease-in-out 760ms 1,
    ticket-glow 850ms ease-in-out 950ms 1,
    ticket-hold 500ms ease 2300ms 1;
}
.inflate-stage-card::before,
.inflate-stage-card::after {
  content: '';
  position: absolute;
  top: 58%;
  width: 34px;
  height: 34px;
  border-radius: 50%;
  background: rgba(20, 18, 16, 0.58);
  transform: translateY(-50%);
}
.inflate-stage-card::before { left: -17px; }
.inflate-stage-card::after { right: -17px; }
.stage-ribbon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 26px;
  padding: 0 12px;
  color: #7a2c00;
  font-size: 13px;
  font-weight: 700;
  border-radius: 999px;
  background: linear-gradient(180deg, #fff4bf, #ffc94a);
}
.stage-title {
  margin: 14px 0 16px;
  font-size: 26px;
  font-weight: 800;
  letter-spacing: 0;
  text-shadow: 0 2px 10px rgba(92, 22, 12, 0.28);
}
.stage-ticket {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) 1px minmax(0, 0.9fr);
  align-items: stretch;
  min-height: 136px;
  border-radius: 18px;
  background: #fff8ec;
  color: #8b2a14;
  box-shadow: inset 0 -8px 18px rgba(255, 180, 68, 0.18);
}
.ticket-main,
.ticket-side {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-width: 0;
}
.ticket-main span,
.ticket-side span {
  color: #b15f2a;
  font-size: 13px;
}
.ticket-main strong {
  font-size: clamp(38px, 10vw, 58px);
  line-height: 1;
  color: #f0442e;
  font-weight: 900;
  animation: amount-pop 420ms ease 1800ms 1;
}
.ticket-side strong {
  font-size: 18px;
  color: #8b2a14;
}
.ticket-side em {
  min-height: 22px;
  color: #ff5a24;
  font-style: normal;
  font-size: 18px;
  font-weight: 800;
  animation: delta-pop 380ms cubic-bezier(.2, 1.35, .32, 1) both;
}
.ticket-divider {
  height: 78%;
  align-self: center;
  border-left: 1px dashed rgba(221, 99, 36, 0.56);
}
.stage-meta {
  margin-top: 14px;
  color: rgba(255, 255, 255, 0.86);
  font-size: 13px;
}
.inflate-overlay.is-reduced-motion {
  animation: overlay-fade-in 120ms ease forwards, overlay-fade-out 180ms ease 820ms forwards;
}
.inflate-overlay.is-reduced-motion .inflate-stage-card,
.inflate-overlay.is-reduced-motion .ticket-main strong,
.inflate-overlay.is-reduced-motion .ticket-side em {
  animation: none;
}

@keyframes coupon-pop {
  0% { transform: scale(1); }
  45% { transform: scale(1.018); }
  75% { transform: scale(0.996); }
  100% { transform: scale(1); }
}

@keyframes pulse-soft {
  0%, 100% { transform: scale(1); box-shadow: 0 0 0 rgba(255, 179, 0, 0); }
  50% { transform: scale(1.02); box-shadow: 0 0 0 4px rgba(255, 179, 0, 0.16); }
}

@keyframes claim-press {
  0% { transform: scale(1); }
  55% { transform: scale(0.94); }
  100% { transform: scale(1); }
}

@keyframes delta-float {
  0% { opacity: 0; transform: translateY(6px); }
  18% { opacity: 1; }
  100% { opacity: 0; transform: translateY(-16px); }
}

@keyframes overlay-fade-in {
  from { opacity: 0; }
  to { opacity: 1; }
}

@keyframes overlay-fade-out {
  from { opacity: 1; }
  to { opacity: 0; }
}

@keyframes ticket-rise {
  0% { opacity: 0; transform: translateY(120px) scale(0.55); }
  74% { opacity: 1; transform: translateY(-12px) scale(1.08); }
  100% { opacity: 1; transform: translateY(0) scale(1); }
}

@keyframes ticket-breathe {
  0%, 100% { transform: scale(1); }
  50% { transform: scale(1.025); }
}

@keyframes ticket-shake {
  0%, 100% { transform: translateX(0) scale(1); }
  22% { transform: translateX(-5px) scale(1.01); }
  48% { transform: translateX(4px) scale(1.01); }
  72% { transform: translateX(-2px) scale(1); }
}

@keyframes ticket-glow {
  0%, 100% { box-shadow: 0 26px 70px rgba(89, 34, 12, 0.38), 0 0 0 1px rgba(255, 236, 179, 0.22) inset; }
  50% { box-shadow: 0 28px 76px rgba(89, 34, 12, 0.4), 0 0 52px rgba(255, 205, 64, 0.68), 0 0 0 1px rgba(255, 236, 179, 0.3) inset; }
}

@keyframes ticket-hold {
  from, to { transform: scale(1); }
}

@keyframes amount-pop {
  0%, 100% { transform: scale(1); }
  48% { transform: scale(1.18); }
}

@keyframes delta-pop {
  from { opacity: 0; transform: translateY(8px) scale(0.8); }
  to { opacity: 1; transform: translateY(0) scale(1); }
}

@media (max-width: 720px) {
  .section-head { align-items: flex-start; flex-direction: column; }
  .coupon-item { align-items: stretch; flex-direction: column; gap: 10px; }
  .coupon-value { min-width: 0; text-align: left; }
  .coupon-actions { align-items: flex-start; flex-direction: row; flex-wrap: wrap; }
  .inflate-delta { right: 16px; bottom: 56px; }
  .inflate-overlay { padding: 18px; }
  .inflate-stage-card { width: min(88vw, 360px); padding: 20px 15px 16px; border-radius: 20px; }
  .stage-title { font-size: 22px; }
  .stage-ticket { min-height: 124px; grid-template-columns: minmax(0, 1.35fr) 1px minmax(0, 0.95fr); }
  .ticket-side strong,
  .ticket-side em { font-size: 16px; }
}

@media (prefers-reduced-motion: reduce) {
  .coupon-item,
  .coupon-item.inflate-success,
  .pulse-button,
  .claim-pressing,
  .inflate-delta,
  .inflate-overlay,
  .inflate-stage-card,
  .ticket-main strong,
  .ticket-side em {
    animation: none;
    transition: none;
  }
}
</style>
