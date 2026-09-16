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
        <div v-for="t in templates" :key="t.id" class="coupon-item">
          <div class="coupon-value">
            <strong>￥{{ fenToYuan(t.faceValue) }}</strong>
            <span>{{ thresholdText(fenToYuan(t.threshold)) }}</span>
          </div>
          <div class="coupon-info">
            <h3>{{ t.name }}</h3>
            <p class="meta">{{ typeText(t.type) }} · 剩余 {{ t.remainingStock }} 张</p>
          </div>
          <el-button type="primary" :disabled="claiming" @click="handleClaim(t)">领取</el-button>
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
        <div v-for="c in coupons" :key="c.code" class="coupon-item" :class="c.displayStatus">
          <div class="coupon-value">
            <strong v-if="c.type === 3">{{ c.discountRate }} 折</strong>
            <strong v-else-if="c.type === 5">免配送费</strong>
            <strong v-else>￥{{ formatMoney(c.faceValue) }}</strong>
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
              <el-button v-if="c.inflateMode !== 2" :disabled="inflating" @click="handleInflate(c)">膨胀</el-button>
              <el-button
                v-for="(_, taskType) in c.inflateTaskRules || {}"
                v-else
                :key="taskType"
                :disabled="inflating"
                @click="handleInflate(c, taskType)"
              >
                {{ taskText(taskType) }}膨胀
              </el-button>
            </template>
          </div>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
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
const claiming = ref(false)
const inflating = ref(false)
const inflateResult = ref(null)
const inflateError = ref(null)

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

const handleClaim = async (template) => {
  claimError.value = ''
  claiming.value = true
  try {
    await claimCoupon(template.id, newRequestId())
    tab.value = 'unused'
    await Promise.all([loadCoupons(), loadTemplates()])
  } catch (error) {
    claimError.value = error?.message || '领取失败'
  } finally {
    claiming.value = false
  }
}

const handleInflate = async (coupon, taskType) => {
  inflateResult.value = null
  inflateError.value = null
  inflating.value = true
  try {
    const result = taskType
      ? await inflateCoupon(coupon.code, newRequestId(), taskType)
      : await inflateCoupon(coupon.code, newRequestId())
    inflateResult.value = { ...result, code: coupon.code }
    await loadCoupons()
  } catch (error) {
    inflateError.value = { code: coupon.code, message: error?.message || '膨胀失败' }
  } finally {
    inflating.value = false
  }
}

const canInflate = (c) =>
  c.displayStatus === 'unused' && c.inflatable && (c.inflateCount || 0) < (c.inflateTimes || 0)

const formatMoney = (value) => Number(value || 0).toFixed(2)
const formatTime = (value) => String(value || '').replace('T', ' ').slice(0, 16)
const thresholdText = (yuan) => (Number(yuan) > 0 ? `满 ${yuan} 可用` : '无门槛')
const typeText = (type) => ({ 1: '无门槛券', 2: '满减券', 3: '折扣券', 4: '品类券', 5: '免配送费券' }[type] || '红包')
const statusText = (status) => ({ unused: '未使用', used: '已使用', expired: '已过期' }[status] || status)
const taskText = (taskType) => ({ BROWSE_SHOPS: '逛店', SHARE: '分享', ORDER: '下单' }[taskType] || taskType)

watch(tab, loadCoupons)

onMounted(() => {
  loadCoupons()
  loadTemplates()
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
  display: flex; align-items: center; gap: 16px;
  padding: 12px 16px; border: 1px solid #ebeef5; border-radius: 8px; background: #fff;
}
.coupon-item.used, .coupon-item.expired { opacity: 0.6; }
.coupon-value { min-width: 110px; text-align: center; color: #f56c6c; }
.coupon-value strong { display: block; font-size: 22px; }
.coupon-value span { font-size: 12px; color: #909399; }
.coupon-info { flex: 1; }
.coupon-info h3 { margin: 0 0 4px; font-size: 15px; }
.coupon-actions { display: flex; flex-direction: column; align-items: flex-end; gap: 6px; }
.meta { margin: 0; color: #909399; font-size: 12px; }
.ok { margin: 4px 0 0; color: #67c23a; font-size: 13px; }
.error { color: #f56c6c; }
.state { padding: 12px 0; color: #909399; }
.state.error { color: #f56c6c; }
</style>
