<template>
  <main class="wallet-admin">
    <h1>钱包规则</h1>
    <p v-if="message" role="status">{{ message }}</p>
    <section>
      <h2>{{ editing === null ? '新增规则' : '编辑规则' }}</h2>
      <form data-form="rule" @submit.prevent="save">
        <label>规则类型
          <select v-model="form.kind" name="kind">
            <option v-for="(title, key) in titles" :key="key" :value="key">{{ title }}</option>
          </select>
        </label>
        <label v-for="field in fields[form.kind]" :key="field">
          {{ labels[field] }}
          <input v-model.number="form[field]" :name="field" type="number" min="0"
                 :step="steps[field] || '0.01'" required />
        </label>
        <button class="el-button el-button--primary" :disabled="busy">保存规则</button>
        <button v-if="editing !== null" type="button" class="el-button" @click="reset">取消编辑</button>
      </form>
    </section>
    <section>
      <h2>现有规则</h2>
      <table>
        <thead><tr><th>类型</th><th>参数</th><th>状态</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="rule in rules" :key="rule.id">
            <td>{{ titles[rule.kind] }}</td>
            <td><span v-for="field in fields[rule.kind]" :key="field">{{ labels[field] }} {{ rule[field] }}　</span></td>
            <td>{{ rule.enabled ? '启用' : '停用' }}</td>
            <td>
              <button data-action="edit-rule" class="el-button" @click="edit(rule)">编辑</button>
              <button data-action="toggle-rule" class="el-button" :disabled="busy" @click="toggle(rule)">
                {{ rule.enabled ? '停用' : '启用' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </section>
    <section>
      <div class="section-head">
        <h2>账户与透支</h2>
        <button data-action="accrue" class="el-button" :disabled="busy" @click="accrue">按今天的日期计息</button>
      </div>
      <table>
        <thead><tr><th>所属账号</th><th>透支本金</th><th>待还利息</th><th>透支额度（元）</th></tr></thead>
        <tbody>
          <tr v-for="wallet in accounts" :key="wallet.id">
            <td>{{ roles[wallet.ownerType] }} · {{ wallet.ownerId }}</td>
            <td>{{ money(wallet.usedOverdraft) }}</td><td>{{ money(wallet.accruedInterest) }}</td>
            <td>
              <form v-if="wallet.ownerType === 'CUSTOMER'" @submit.prevent="limit(wallet)">
                <input type="number" v-model.number="limits[wallet.id]" min="0" step="0.01" required aria-label="透支额度" />
                <button class="el-button" :disabled="busy">调整</button>
              </form>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-if="total > pageSize">
        <button class="el-button" :disabled="page === 1" @click="loadAccounts(page - 1)">上一页</button>
        第 {{ page }} 页
        <button class="el-button" :disabled="page * pageSize >= total" @click="loadAccounts(page + 1)">下一页</button>
      </div>
    </section>
  </main>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import * as api from '../../api/wallet'

const titles = { RECHARGE_REWARD: '充值满赠', WITHDRAW_FEE: '提现手续费', OVERDRAFT_POLICY: 'VIP 透支' }
const roles = { CUSTOMER: '顾客', MERCHANT: '商家', PLATFORM: '平台' }
const fields = {
  RECHARGE_REWARD: ['thresholdAmount', 'rewardAmount'],
  WITHDRAW_FEE: ['feeRate', 'minimumFee'],
  OVERDRAFT_POLICY: ['defaultLimit', 'graceDays', 'dailyRate'],
}
const labels = {
  thresholdAmount: '满赠门槛（元）', rewardAmount: '赠金（元）', feeRate: '手续费率（0 至 1）',
  minimumFee: '最低手续费（元）', defaultLimit: '默认额度（元）', graceDays: '免息天数', dailyRate: '日利率（0 至 1）',
}
const steps = { feeRate: '0.000001', dailyRate: '0.000001', graceDays: '1' }
const initial = () => ({
  kind: 'RECHARGE_REWARD', enabled: true, thresholdAmount: 100, rewardAmount: 5,
  feeRate: 0.1, minimumFee: 0.01, defaultLimit: 500, graceDays: 7, dailyRate: 0.0005,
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
const money = value => Number(value || 0).toFixed(2)

function reset() {
  editing.value = null
  Object.assign(form, initial())
}

function edit(rule) {
  reset()
  editing.value = rule.id
  form.kind = rule.kind
  form.enabled = rule.enabled
  for (const key of fields[rule.kind]) form[key] = rule[key]
}

async function loadAccounts(number) {
  try {
    const result = await api.listWallets({ page: number, pageSize })
    page.value = number
    total.value = result.total
    accounts.value = result.records
    for (const row of result.records) limits[row.id] = row.overdraftLimit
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
  for (const field of fields[form.kind]) data[field] = Number(form[field])
  return apply(async () => {
    await api.saveRule(editing.value, data)
    reset()
  }, '规则已保存')
}

const toggle = rule => apply(() => api.changeRuleStatus(rule.id, !rule.enabled), '规则状态已更新')
const accrue = () => apply(() => api.accrueInterest(), '已完成本次计息')
const limit = wallet => apply(() => api.adjustLimit(wallet.id, limits[wallet.id]), '透支额度已更新')

onMounted(() => refresh().catch(error => { message.value = error.message }))
</script>

<style scoped>
.wallet-admin {
  display: grid;
  gap: 18px;
}

section {
  background: white;
  border: 1px solid #dcdfe6;
  padding: 20px;
  border-radius: 10px;
  overflow-x: auto;
}

h1, h2 {
  margin: 0 0 12px;
}

h2 {
  font-size: 18px;
}

form, .section-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

label {
  display: grid;
  gap: 6px;
}

select, input {
  padding: 7px;
  border: 1px solid #c0c4cc;
  border-radius: 5px;
  max-width: 160px;
}

table {
  width: 100%;
  border-collapse: collapse;
}

td, th {
  padding: 10px;
  text-align: left;
  border-bottom: 1px solid #ebeef5;
}

</style>
