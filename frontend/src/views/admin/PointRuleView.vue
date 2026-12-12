<template>
  <div class="workspace-page point-rule-page">
    <header class="workspace-heading">
      <h1>积分规则</h1>
    </header>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="notice" role="status">{{ notice }}</p>

    <section class="rule-section">
      <h2>{{ editingId === null ? '新增规则' : '编辑规则' }}</h2>
      <form class="rule-fields" @submit.prevent="save">
        <label>
          规则名称
          <input v-model.trim="form.name" name="name" maxlength="50" required />
        </label>
        <label>
          规则类型
          <select v-model="form.ruleType" name="ruleType">
            <option value="EARN">获取积分</option>
            <option value="DEDUCT">订单抵扣</option>
          </select>
        </label>

        <template v-if="isDeduction">
          <label>
            每元所需积分
            <input v-model.number="form.pointsPerYuan" name="pointsPerYuan" type="number" min="1" step="1" required />
          </label>
          <label>
            最大抵扣比例（0 至 1）
            <input v-model.number="form.maxDeductRatio" name="maxDeductRatio" type="number" min="0" max="1" step="0.0001" required />
          </label>
        </template>
        <template v-else>
          <label>
            获取渠道
            <select v-model="form.channel" name="channel">
              <option v-for="(label, key) in channels" :key="key" :value="key">{{ label }}</option>
            </select>
          </label>
          <label v-if="form.channel === 'ORDER'">
            发放方式
            <select v-model="form.earnType" name="earnType">
              <option value="RATIO">按金额比例</option>
              <option value="FIXED">固定积分</option>
            </select>
          </label>
          <label v-if="usesRatio">
            每元获得积分
            <input v-model.number="form.ratio" name="ratio" type="number" min="0.0001" step="0.0001" required />
          </label>
          <label v-else>
            固定奖励积分
            <input v-model.number="form.fixedPoints" name="fixedPoints" type="number" min="1" step="1" required />
          </label>
          <label>
            积分有效期（天）
            <input v-model.number="form.validDays" name="validDays" type="number" min="1" step="1" required />
          </label>
        </template>

        <label v-if="isDeduction || form.channel === 'ORDER'">
          最低订单金额（元）
          <input v-model.number="form.minOrderAmount" name="minOrderAmount" type="number" min="0" step="0.01" />
        </label>
        <label>
          生效起始日
          <input v-model="form.effectiveFrom" name="effectiveFrom" type="date" />
        </label>
        <label>
          生效截止日
          <input v-model="form.effectiveTo" name="effectiveTo" type="date" />
        </label>
        <label class="rule-enabled">
          <input v-model="form.enabled" type="checkbox" name="enabled" />
          保存后启用
        </label>
        <div class="rule-actions">
          <button type="submit" class="el-button el-button--primary" :disabled="busy">保存规则</button>
          <button v-if="editingId !== null" type="button" class="el-button" :disabled="busy" @click="resetForm">
            取消编辑
          </button>
        </div>
      </form>
      <p v-if="!isDeduction && ['COMMENT', 'BIRTHDAY'].includes(form.channel)" class="rule-hint">
        此渠道的规则可以保存，接入对应业务后才会发放积分。
      </p>
    </section>

    <section class="rule-section" aria-label="现有积分规则" :aria-busy="loading">
      <h2>现有规则</h2>
      <p v-if="loading && !rules.length">正在读取规则…</p>
      <p v-else-if="!rules.length && !error">暂无积分规则</p>
      <button v-if="error && !rules.length" type="button" class="el-button" :disabled="loading" @click="loadRules">
        重新加载
      </button>
      <div v-if="rules.length" class="table-scroll">
        <table>
          <thead>
            <tr>
              <th scope="col">规则</th>
              <th scope="col">参数</th>
              <th scope="col">生效日期</th>
              <th scope="col">状态</th>
              <th scope="col">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="rule in rules" :key="rule.id">
              <td>
                <strong>{{ rule.name }}</strong>
                <p class="rule-hint">{{ channels[rule.channel] }} · {{ rule.ruleType === 'DEDUCT' ? '抵扣' : '获取' }}</p>
              </td>
              <td>{{ summarize(rule) }}</td>
              <td>{{ rule.effectiveFrom || '不限' }} 至 {{ rule.effectiveTo || '不限' }}</td>
              <td>{{ rule.enabled ? '已启用' : '已停用' }}</td>
              <td>
                <div class="rule-actions">
                  <button type="button" class="el-button" :disabled="busy" @click="edit(rule)">编辑</button>
                  <button type="button" class="el-button" :disabled="busy" @click="toggle(rule)">
                    {{ rule.enabled ? '停用' : '启用' }}
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { getPointRules, savePointRule, setPointRuleEnabled } from '../../api/pointRules'

const channels = { ORDER: '订单', COMMENT: '评论', ACTIVITY: '活动（每日签到）', BIRTHDAY: '生日' }

const initial = () => ({
  name: '',
  ruleType: 'EARN',
  channel: 'ORDER',
  earnType: 'RATIO',
  ratio: 1,
  fixedPoints: 10,
  validDays: 365,
  minOrderAmount: 0,
  pointsPerYuan: 100,
  maxDeductRatio: 0.5,
  effectiveFrom: '',
  effectiveTo: '',
  enabled: true,
})

const form = reactive(initial())
const rules = ref([])
const editingId = ref(null)
const busy = ref(false)
const loading = ref(false)
const error = ref('')
const notice = ref('')
const isDeduction = computed(() => form.ruleType === 'DEDUCT')
const usesRatio = computed(() => form.channel === 'ORDER' && form.earnType === 'RATIO')

async function loadRules() {
  loading.value = true
  error.value = ''
  try {
    rules.value = await getPointRules()
  } catch (failure) {
    error.value = failure?.message || '积分规则加载失败'
  } finally {
    loading.value = false
  }
}

function resetForm() {
  editingId.value = null
  Object.assign(form, initial())
}

function edit(rule) {
  editingId.value = rule.id
  error.value = ''
  notice.value = ''
  Object.assign(form, initial(), Object.fromEntries(Object.entries(rule).filter(([key, value]) =>
    key !== 'id' && value != null,
  )))
}

function payload() {
  const channel = isDeduction.value ? 'ORDER' : form.channel
  const fields = {
    name: form.name,
    ruleType: form.ruleType,
    channel,
    enabled: form.enabled,
    minOrderAmount: channel === 'ORDER' ? Number(form.minOrderAmount || 0) : 0,
    effectiveFrom: form.effectiveFrom || null,
    effectiveTo: form.effectiveTo || null,
  }
  if (isDeduction.value) {
    return { ...fields, pointsPerYuan: form.pointsPerYuan, maxDeductRatio: form.maxDeductRatio }
  }
  return {
    ...fields,
    validDays: form.validDays,
    ...(usesRatio.value
      ? { earnType: 'RATIO', ratio: form.ratio }
      : { earnType: 'FIXED', fixedPoints: form.fixedPoints }),
  }
}

async function mutate(action, message) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    await action()
    notice.value = message
    await loadRules()
  } catch (failure) {
    error.value = failure?.message || '积分规则操作失败'
  } finally {
    busy.value = false
  }
}

function save() {
  return mutate(async () => {
    await savePointRule(editingId.value, payload())
    resetForm()
  }, '积分规则已保存')
}

function toggle(rule) {
  return mutate(
    async () => {
      await setPointRuleEnabled(rule.id, !rule.enabled)
      if (editingId.value === rule.id) form.enabled = !rule.enabled
    },
    rule.enabled ? '积分规则已停用' : '积分规则已启用',
  )
}

function summarize(rule) {
  const minimum = rule.minOrderAmount > 0 ? ` · 最低订单 ¥${rule.minOrderAmount}` : ''
  if (rule.ruleType === 'DEDUCT') {
    const cap = Number((rule.maxDeductRatio * 100).toFixed(2))
    return `每元 ${rule.pointsPerYuan} 积分 · 上限 ${cap}%${minimum}`
  }
  const award = rule.earnType === 'FIXED' ? `${rule.fixedPoints} 积分` : `每元 ${rule.ratio} 积分`
  return `${award} · 有效期 ${rule.validDays} 天${minimum}`
}

onMounted(loadRules)
</script>

<style scoped>
.point-rule-page,
.rule-section {
  display: grid;
  gap: 1rem;
}

.rule-section {
  padding: 1rem;
  border: 1px solid color-mix(in srgb, currentColor 14%, transparent);
  border-radius: 0.75rem;
}

.rule-fields {
  display: grid;
  gap: 0.9rem;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr));
}

.rule-fields label {
  display: grid;
  gap: 0.4rem;
}

.rule-fields :is(input:not([type='checkbox']), select) {
  min-width: 0;
  padding: 0.5rem;
  border: 1px solid color-mix(in srgb, currentColor 25%, transparent);
  border-radius: 0.35rem;
}

.rule-fields .rule-enabled,
.rule-actions {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  flex-wrap: wrap;
}

.rule-hint {
  margin: 0.2rem 0 0;
  opacity: 0.8;
}

.error {
  color: #b42318;
}

.table-scroll {
  overflow-x: auto;
}

table {
  width: 100%;
  text-align: left;
  border-collapse: collapse;
}

th,
td {
  padding: 0.55rem;
  border-bottom: 1px solid color-mix(in srgb, currentColor 14%, transparent);
}
</style>
