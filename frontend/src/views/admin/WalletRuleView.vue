<template>
  <div class="workspace-page wallet-admin">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Platform admin</p>
        <h1>钱包规则</h1>
      </div>
    </header>
    <p v-if="message" class="feedback" role="status">{{ message }}</p>
    <section>
      <h2>{{ editing === null ? '新增规则' : '编辑规则' }}</h2>
      <form class="rule-fields" data-form="rule" @submit.prevent="save">
        <label
          >规则类型
          <select v-model="form.kind" name="kind">
            <option v-for="(title, key) in titles" :key="key" :value="key">{{ title }}</option>
          </select>
        </label>
        <label v-for="field in fields[form.kind]" :key="field">
          {{ labels[field] }}
          <input
            v-model.number="form[field]"
            :name="field"
            type="number"
            min="0"
            :step="steps[field] || '0.01'"
            required
          />
        </label>
        <button class="el-button el-button--primary" :disabled="busy">保存规则</button>
        <button v-if="editing !== null" type="button" class="el-button" @click="reset">
          取消编辑
        </button>
      </form>
    </section>
    <section>
      <h2>现有规则</h2>
      <div class="table-scroll">
        <table>
          <thead>
            <tr>
              <th scope="col">类型</th>
              <th scope="col">参数</th>
              <th scope="col">状态</th>
              <th scope="col">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="rule in rules" :key="rule.id">
              <td data-label="类型">{{ titles[rule.kind] }}</td>
              <td data-label="参数">
                <div class="rule-values">
                  <span v-for="field in fields[rule.kind]" :key="field">
                    {{ labels[field] }} <strong>{{ rule[field] }}</strong>
                  </span>
                </div>
              </td>
              <td data-label="状态">
                <MomentsInkSwitch
                  as-button
                  data-action="toggle-rule"
                  :model-value="rule.enabled"
                  :aria-label="titles[rule.kind] + '启用状态'"
                  :disabled="busy"
                  @change="toggle(rule)"
                  >{{ rule.enabled ? '启用' : '停用' }}</MomentsInkSwitch
                >
              </td>
              <td data-label="操作">
                <button data-action="edit-rule" class="el-button" @click="edit(rule)">编辑</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
    <section>
      <div class="section-head">
        <h2>账户与透支</h2>
        <button data-action="accrue" class="el-button" :disabled="busy" @click="accrue">
          按今天的日期计息
        </button>
      </div>
      <div class="table-scroll">
        <table>
          <thead>
            <tr>
              <th scope="col">所属账号</th>
              <th scope="col">透支本金</th>
              <th scope="col">待还利息</th>
              <th scope="col">透支额度（元）</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="wallet in accounts" :key="wallet.id">
              <td data-label="所属账号">{{ roles[wallet.ownerType] }} · {{ wallet.ownerId }}</td>
              <td data-label="透支本金">{{ money(wallet.usedOverdraft) }}</td>
              <td data-label="待还利息">{{ money(wallet.accruedInterest) }}</td>
              <td data-label="透支额度（元）">
                <form
                  v-if="wallet.ownerType === 'CUSTOMER'"
                  class="limit-form"
                  @submit.prevent="limit(wallet)"
                >
                  <input
                    v-model.number="limits[wallet.id]"
                    type="number"
                    min="0"
                    step="0.01"
                    required
                    aria-label="透支额度"
                  />
                  <button class="el-button" :disabled="busy">调整</button>
                </form>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-if="total > pageSize" class="rule-pages">
        <button class="el-button" :disabled="page === 1" @click="loadAccounts(page - 1)">
          上一页
        </button>
        第 {{ page }} 页
        <button
          class="el-button"
          :disabled="page * pageSize >= total"
          @click="loadAccounts(page + 1)"
        >
          下一页
        </button>
      </div>
    </section>
  </div>
</template>

<script setup>
import MomentsInkSwitch from '@/components/moments/MomentsInkSwitch.vue'
import { onMounted, reactive, ref } from 'vue'
import * as api from '../../api/wallet'

const titles = {
  RECHARGE_REWARD: '充值满赠',
  WITHDRAW_FEE: '提现手续费',
  OVERDRAFT_POLICY: 'VIP 透支',
}
const roles = { CUSTOMER: '顾客', MERCHANT: '商家', PLATFORM: '平台' }
const fields = {
  RECHARGE_REWARD: ['thresholdAmount', 'rewardAmount'],
  WITHDRAW_FEE: ['feeRate', 'minimumFee'],
  OVERDRAFT_POLICY: ['defaultLimit', 'graceDays', 'dailyRate'],
}
const labels = {
  thresholdAmount: '满赠门槛（元）',
  rewardAmount: '赠金（元）',
  feeRate: '手续费率（0 至 1）',
  minimumFee: '最低手续费（元）',
  defaultLimit: '默认额度（元）',
  graceDays: '免息天数',
  dailyRate: '日利率（0 至 1）',
}
const steps = { feeRate: '0.000001', dailyRate: '0.000001', graceDays: '1' }
const initial = () => ({
  kind: 'RECHARGE_REWARD',
  enabled: true,
  thresholdAmount: 100,
  rewardAmount: 5,
  feeRate: 0.1,
  minimumFee: 0.01,
  defaultLimit: 500,
  graceDays: 7,
  dailyRate: 0.0005,
})
const form = reactive(initial())
const editing = ref(null)
const rules = ref([])
const accounts = ref([])
const limits = reactive({})
const message = ref('')
const busy = ref(false)
const page = ref(1)
const total = ref(0)
const pageSize = 10
const money = (value) => Number(value || 0).toFixed(2)

function reset() {
  editing.value = null
  Object.assign(form, initial())
}

function edit(rule) {
  reset()
  editing.value = rule.id
  form.kind = rule.kind
  form.enabled = rule.enabled
  for (const key of fields[rule.kind]) {
    form[key] = rule[key]
  }
}

async function loadAccounts(number) {
  try {
    const result = await api.listWallets({ page: number, pageSize })
    page.value = number
    total.value = result.total
    accounts.value = result.records
    for (const row of result.records) {
      limits[row.id] = row.overdraftLimit
    }
  } catch (error) {
    message.value = error.message
  }
}

async function refresh() {
  rules.value = await api.getRules()
  await loadAccounts(page.value)
}

async function apply(operation, done) {
  if (busy.value) {
    return
  }
  busy.value = true
  try {
    await operation()
    message.value = done
    await refresh()
  } catch (error) {
    message.value = error.message
  } finally {
    busy.value = false
  }
}

function save() {
  const data = { kind: form.kind, enabled: form.enabled }
  for (const field of fields[form.kind]) {
    data[field] = Number(form[field])
  }
  return apply(async () => {
    await api.saveRule(editing.value, data)
    reset()
  }, '规则已保存')
}

function toggle(rule) {
  const enabled = !rule.enabled
  return apply(async () => {
    await api.changeRuleStatus(rule.id, enabled)
    if (editing.value === rule.id) {
      form.enabled = enabled
    }
  }, '规则状态已更新')
}

const accrue = () => apply(() => api.accrueInterest(), '已完成本次计息')
const limit = (wallet) =>
  apply(() => api.adjustLimit(wallet.id, limits[wallet.id]), '透支额度已更新')

onMounted(() =>
  refresh().catch((error) => {
    message.value = error.message
  }),
)
</script>

<style src="../../assets/workspace-pages.css"></style>

<style scoped>
.wallet-admin section {
  min-width: 0;
  padding: 24px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
}

.wallet-admin h2 {
  margin: 0 0 16px;
  font-size: 18px;
}

.rule-fields,
.section-head,
.limit-form,
.rule-pages {
  display: flex;
  flex-wrap: wrap;
  align-items: end;
  gap: 12px;
}

.section-head {
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.section-head h2 {
  margin: 0;
}

label {
  display: grid;
  gap: 7px;
  color: var(--ink-secondary);
  font-size: 13px;
}

select,
input {
  max-width: 160px;
  min-height: 38px;
  padding: 8px 12px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-control);
  background: var(--bg-surface);
  color: var(--ink-primary);
  font: inherit;
}

.table-scroll {
  overflow-x: auto;
}

table {
  width: 100%;
  border-collapse: collapse;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.02em;
}

td,
th {
  padding: 14px 10px;
  text-align: left;
  border-bottom: 1px solid var(--border-hairline);
  white-space: nowrap;
}

th {
  color: var(--ink-muted);
  font-size: 13px;
  font-weight: 400;
}

td {
  color: var(--ink-secondary);
  font-size: 14px;
}

.rule-values {
  display: grid;
  gap: 4px;
  color: var(--ink-muted);
  font-size: 13px;
}

.rule-values strong {
  color: var(--ink-primary);
  font-weight: 600;
}

.limit-form {
  align-items: center;
  flex-wrap: nowrap;
}

.rule-pages {
  justify-content: end;
  align-items: center;
  margin-top: 16px;
}

.feedback {
  padding: 12px 16px;
  margin: 0;
  border-radius: var(--radius-control);
  background: var(--accent-amber-soft);
}

@media (max-width: 620px) {
  .wallet-admin section {
    padding: 16px;
  }

  table,
  tbody {
    display: block;
  }

  thead {
    position: absolute;
    width: 1px;
    height: 1px;
    overflow: hidden;
    clip-path: inset(50%);
  }

  tbody tr {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    align-items: start;
    gap: 12px;
    padding: 14px 0;
    border-top: 1px solid var(--border-hairline);
  }

  td {
    display: grid;
    gap: 4px;
    justify-items: start;
    padding: 0;
    border: 0;
    white-space: normal;
  }

  td::before {
    color: var(--ink-muted);
    font-size: 13px;
    content: attr(data-label);
  }

  td:has(.limit-form) {
    grid-column: 1 / -1;
  }

  .rule-fields .el-button + .el-button {
    margin-left: 0;
  }
}
</style>
