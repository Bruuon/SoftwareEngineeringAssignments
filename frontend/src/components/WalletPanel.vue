<template>
  <main class="wallet-page">
    <h1>{{ merchant ? '店铺钱包' : '我的钱包' }}</h1>
    <p v-if="message" role="status">{{ message }}</p>
    <p v-if="loading">正在读取钱包…</p>
    <template v-if="balance">
      <section class="balances" aria-label="账户余额">
        <article v-for="item in cards" :key="item.key">
          <span>{{ item.label }}</span>
          <strong>￥{{ money(balance[item.key]) }}</strong>
        </article>
      </section>
      <div class="wallet-actions">
        <button v-for="(title, key) in actions" :key="key" :data-action="key"
                class="el-button" :disabled="busy" @click="open(key)">{{ title }}</button>
        <button v-if="!merchant && !balance.vipFlag" class="el-button" data-action="vip"
                :disabled="busy" @click="activate">开通体验 VIP</button>
      </div>
      <section v-if="action" class="wallet-form" role="dialog" :aria-label="actions[action]">
        <h2>{{ actions[action] }}</h2>
        <form @submit.prevent="submit">
          <label>金额（元）
            <input v-model="amount" name="amount" required inputmode="decimal"
                   type="text" pattern="[0-9]+(\.[0-9]{1,2})?" />
          </label>
          <label v-if="action === 'withdraw'">收款银行卡
            <input v-model.trim="card" name="bankCardNo" required autocomplete="off" />
          </label>
          <p v-if="action === 'recharge'">预计赠金 ￥{{ money(reward) }}</p>
          <p v-if="action === 'withdraw'">
            手续费 ￥{{ money(preview.fee) }}，预计到账 ￥{{ money(preview.net) }}，
            收回赠金 ￥{{ money(preview.recovered) }}
          </p>
          <p v-if="action === 'repay'">通过模拟银行卡还款，先还利息，再还透支本金。</p>
          <button class="el-button el-button--primary" :disabled="busy">确认{{ actions[action] }}</button>
          <button class="el-button" type="button" :disabled="busy" @click="action = ''">取消</button>
        </form>
      </section>
      <section class="ledger">
        <h2>交易流水</h2>
        <label>交易类型
          <select v-model="filter" name="txType" @change="loadEntries(1)">
            <option value="">全部</option>
            <option v-for="(label, type) in types" :key="type" :value="type">{{ label }}</option>
          </select>
        </label>
        <table>
          <thead><tr><th>时间</th><th>交易类型</th><th>方向</th><th>金额</th><th>业务单号</th></tr></thead>
          <tbody>
            <tr v-for="entry in entries" :key="entry.txNo">
              <td>{{ entry.createdAt?.replace('T', ' ') }}</td>
              <td>{{ types[entry.txType] || entry.txType }}</td><td>{{ entry.direction }}</td>
              <td>￥{{ money(entry.amount) }}</td><td>{{ entry.bizNo }}</td>
            </tr>
          </tbody>
        </table>
        <p v-if="!entries.length">暂无交易流水</p>
        <div v-if="total > pageSize" class="wallet-actions">
          <button class="el-button" :disabled="page === 1" @click="loadEntries(page - 1)">上一页</button>
          <span>第 {{ page }} 页</span>
          <button class="el-button" :disabled="page * pageSize >= total" @click="loadEntries(page + 1)">下一页</button>
        </div>
      </section>
    </template>
  </main>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import * as api from '../api/wallet'

const props = defineProps({ merchant: Boolean })
const actions = computed(() => props.merchant
  ? { withdraw: '提现' }
  : { recharge: '充值', withdraw: '提现', repay: '还款' })
const types = {
  RECHARGE: '充值', WITHDRAW: '提现', ORDER_PAY_ESCROW: '订单冻结支付',
  ORDER_SETTLE_UNFREEZE: '订单解冻', ORDER_REFUND: '订单退款',
  OVERDRAFT_REPAY: '透支还款', OVERDRAFT_INTEREST: '逾期利息',
}
const cards = computed(() => props.merchant ? [
  { key: 'principalBalance', label: '可提现余额' }, { key: 'frozenBalance', label: '待结算冻结货款' },
] : [
  { key: 'principalBalance', label: '可提现本金' }, { key: 'bonusBalance', label: '奖励金' },
  { key: 'overdraftLimit', label: 'VIP 透支额度' }, { key: 'usedOverdraft', label: '已用透支' },
  { key: 'accruedInterest', label: '待还利息' },
])
const balance = ref(null)
const rules = ref([])
const entries = ref([])
const page = ref(1)
const pageSize = 10
const total = ref(0)
const filter = ref('')
const action = ref('')
const amount = ref('')
const card = ref('')
const requestNo = ref('')
const message = ref('')
const busy = ref(false)
const loading = ref(false)
const money = value => Number(value || 0).toFixed(2)
const reward = computed(() => rules.value.filter(rule =>
  rule.kind === 'RECHARGE_REWARD' && rule.enabled && Number(amount.value) >= rule.thresholdAmount,
).sort((a, b) => b.thresholdAmount - a.thresholdAmount || b.id - a.id)[0]?.rewardAmount || 0)
const fees = computed(() => rules.value.filter(rule => rule.kind === 'WITHDRAW_FEE' && rule.enabled)
  .sort((a, b) => b.id - a.id)[0])
// 数据库金额以元返回。预览先换算为整数分，半分按后台相同的规则进一分。
function inCents(value) {
  const text = String(value ?? '0')
  if (!/^\d{1,10}(\.\d{0,2})?$/.test(text)) {
    return 0n
  }
  const [yuan, fraction = ''] = text.split('.')
  return BigInt(yuan) * 100n + BigInt(fraction.padEnd(2, '0'))
}

function roundRatio(numerator, denominator) {
  return (2n * numerator + denominator) / (2n * denominator)
}

const preview = computed(() => {
  const requested = inCents(amount.value)
  const principal = inCents(balance.value?.principalBalance)
  const bonus = inCents(balance.value?.bonusBalance)
  const rate = BigInt(Math.round(Number(fees.value?.feeRate ?? 0) * 1_000_000))
  const proportional = roundRatio(requested * rate, 1_000_000n)
  const minimum = inCents(fees.value?.minimumFee)
  const fee = proportional < minimum ? minimum : proportional
  const charged = fee > requested ? requested : fee
  const withdrawable = requested < principal ? requested : principal
  const recovered = principal > 0n ? roundRatio(bonus * withdrawable, principal) : 0n
  return {
    fee: Number(charged) / 100,
    net: Number(requested - charged) / 100,
    recovered: Number(recovered) / 100,
  }
})

let querySequence = 0
async function loadEntries(target) {
  const current = ++querySequence
  try {
    const result = await api.transactions({ page: target, pageSize, txType: filter.value || undefined })
    if (current !== querySequence) {
      return
    }
    entries.value = result.records
    total.value = result.total
    page.value = target
  } catch (error) {
    message.value = error.message
  }
}

async function refresh() {
  loading.value = true
  try {
    const result = await api.getWallet()
    balance.value = result.balance
    rules.value = result.rules
    await loadEntries(1)
  } catch (error) {
    message.value = error.message
  } finally {
    loading.value = false
  }
}

function open(key) {
  action.value = key
  amount.value = ''
  card.value = ''
  requestNo.value = Array.from(crypto.getRandomValues(new Uint8Array(16)), byte => byte.toString(16).padStart(2, '0')).join('')
  message.value = ''
}

async function submit() {
  if (busy.value || !action.value) {
    return
  }
  if (!(Number(amount.value) > 0)) {
    message.value = '请输入大于零的金额'
    return
  }
  busy.value = true
  try {
    const data = { amount: amount.value, requestNo: requestNo.value }
    if (action.value === 'withdraw') {
      data.bankCardNo = card.value
    }
    await api[action.value](data)
    message.value = actions.value[action.value] + '成功'
    action.value = ''
    await refresh()
  } catch (error) {
    message.value = error.message
  } finally {
    busy.value = false
  }
}

async function activate() {
  if (busy.value) {
    return
  }
  busy.value = true
  try {
    await api.activateVip()
    await refresh()
  } catch (error) {
    message.value = error.message
  } finally {
    busy.value = false
  }
}

onMounted(refresh)
</script>

<style scoped>
.wallet-page {
  display: grid;
  gap: 18px;
  color: var(--app-text);
}

h1, h2, p {
  margin: 0;
}

h2 {
  font-size: 18px;
  margin-bottom: 14px;
}

.balances {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(135px, 1fr));
  gap: 12px;
}

.balances article, .wallet-form, .ledger {
  padding: 20px;
  background: white;
  border: 1px solid #dcdfe6;
  border-radius: 10px;
}

.balances strong {
  display: block;
  margin-top: 8px;
  font-size: 22px;
}

.wallet-actions, form {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
}

form p {
  width: 100%;
}

label {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

input, select {
  border: 1px solid #c0c4cc;
  border-radius: 5px;
  padding: 8px;
  font: inherit;
}

.ledger {
  overflow-x: auto;
}

table {
  width: 100%;
  margin: 16px 0;
  border-collapse: collapse;
}

td, th {
  padding: 10px 8px;
  text-align: left;
  border-bottom: 1px solid #ebeef5;
}

</style>
