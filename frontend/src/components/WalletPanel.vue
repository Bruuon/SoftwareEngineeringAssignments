<template>
  <div class="wallet-page">
    <header>
      <p class="eyebrow">Digital wallet</p>
      <h1>{{ merchant ? '店铺钱包' : '我的钱包' }}</h1>
    </header>
    <p v-if="message" class="wallet-notice" role="status">{{ message }}</p>
    <p v-if="loading && !balance" role="status">正在读取钱包…</p>

    <template v-if="balance">
      <section class="assets" aria-label="账户余额">
        <article class="balance-card">
          <div class="card-brand">
            <span class="wordmark">eleme·lite</span>
            <div class="card-detail">
              <span v-if="balance.vipFlag" class="vip-badge">VIP 会员</span>
              <AppIcon name="chip" :size="26" />
            </div>
          </div>
          <div class="card-balance">
            <p>总可用余额</p>
            <strong><small>¥</small>{{ money(availableBalance) }}</strong>
          </div>
          <p v-if="merchant && balance.principalBalance < 0" class="wallet-debt">
            后续结算货款将冲抵负余额。
          </p>
          <div class="wallet-actions">
            <button
              v-for="(title, key) in actions"
              :key="key"
              type="button"
              :data-action="key"
              :aria-expanded="action === key"
              :aria-controls="action === key ? 'wallet-action-panel' : undefined"
              :class="{ primary: key === (merchant ? 'withdraw' : 'recharge') }"
              :disabled="busy || (merchant && key === 'withdraw' && balance.principalBalance < 0)"
              @click="open(key, $event.currentTarget)"
            >
              {{ title }}
            </button>
            <button
              v-if="!merchant && !balance.vipFlag"
              type="button"
              data-action="vip"
              :disabled="busy"
              @click="activate"
            >
              开通体验 VIP
            </button>
          </div>
        </article>
        <dl class="metrics">
          <div v-for="metric in metrics" :key="metric.key">
            <dt>{{ metric.label }}</dt>
            <dd>¥{{ money(balance[metric.key]) }}</dd>
          </div>
        </dl>
      </section>

      <Transition name="wallet-panel">
        <section
          v-if="action"
          id="wallet-action-panel"
          ref="actionPanel"
          :key="action"
          class="wallet-form"
          tabindex="-1"
          :aria-label="actions[action]"
        >
          <h2>{{ actions[action] }}</h2>
          <form @submit.prevent="submit">
            <MomentsPlanPicker
              v-if="action === 'recharge'"
              v-model="amount"
              :options="rechargePlans"
              aria-label="快捷充值金额"
            />
            <div class="form-fields">
              <label>
                金额（元）
                <input
                  v-model="amount"
                  name="amount"
                  required
                  inputmode="decimal"
                  type="text"
                  pattern="[0-9]+(\.[0-9]{1,2})?"
                />
              </label>
              <label v-if="action === 'withdraw'">
                收款银行卡
                <input v-model.trim="card" name="bankCardNo" required autocomplete="off" />
              </label>
            </div>
            <div class="preview" aria-live="polite">
              <p v-if="action === 'recharge'">预计赠金 ￥{{ money(reward) }}</p>
              <p v-else-if="action === 'withdraw'">
                手续费 ￥{{ money(preview.fee) }} · 预计到账 ￥{{ money(preview.net) }} · 收回赠金
                ￥{{ money(preview.recovered) }}
              </p>
              <p v-else>通过模拟银行卡还款，先还利息，再还透支本金。</p>
            </div>
            <div class="form-actions">
              <button class="el-button el-button--primary" :disabled="busy">
                确认{{ actions[action] }}
              </button>
              <button class="el-button" type="button" :disabled="busy" @click="closePanel">
                取消
              </button>
            </div>
          </form>
        </section>
      </Transition>

      <section class="ledger">
        <h2>交易流水</h2>
        <div class="filter-scroll">
          <MomentsLeafTabs
            :model-value="filter"
            :options="transactionFilters"
            aria-label="交易类型"
            @change="changeFilter"
          />
        </div>
        <select
          :value="filter"
          name="txType"
          aria-label="交易类型"
          hidden
          @change="changeFilter($event.target.value)"
        >
          <option v-for="option in transactionFilters" :key="option.value" :value="option.value">
            {{ option.label }}
          </option>
        </select>

        <div class="ledger-scroll">
          <table v-if="entries.length">
            <thead>
              <tr>
                <th scope="col">时间</th>
                <th scope="col">交易类型</th>
                <th scope="col">方向</th>
                <th scope="col" class="number">金额</th>
                <th scope="col">业务单号</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="entry in entries" :key="entry.txNo">
                <td class="entry-date">{{ entry.createdAt?.replace('T', ' ') }}</td>
                <td class="entry-name">{{ types[entry.txType] || entry.txType }}</td>
                <td class="entry-direction">{{ entry.direction }}</td>
                <td class="number entry-amount" :class="{ income: entry.direction === '收入' }">
                  {{ amountSign(entry.direction) }}¥{{ money(entry.amount) }}
                </td>
                <td class="entry-reference">
                  <div v-if="entry.bizNo" class="copy-line">
                    <span>{{ entry.bizNo }}</span>
                    <MomentsCopyButton :text="entry.bizNo" />
                  </div>
                  <span v-else>—</span>
                </td>
              </tr>
            </tbody>
          </table>
          <p v-else class="ledger-empty">暂无交易流水</p>
        </div>
        <div v-if="total > pageSize" class="pagination">
          <button class="el-button" :disabled="page === 1" @click="loadEntries(page - 1)">
            上一页
          </button>
          <span>第 {{ page }} 页</span>
          <button
            class="el-button"
            :disabled="page * pageSize >= total"
            @click="loadEntries(page + 1)"
          >
            下一页
          </button>
        </div>
      </section>
    </template>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import AppIcon from './ui/AppIcon.vue'
import MomentsCopyButton from './moments/MomentsCopyButton.vue'
import MomentsLeafTabs from './moments/MomentsLeafTabs.vue'
import MomentsPlanPicker from './moments/MomentsPlanPicker.vue'
import * as api from '../api/wallet'

const props = defineProps({ merchant: Boolean })
const actions = computed(() =>
  props.merchant ? { withdraw: '提现' } : { recharge: '充值', withdraw: '提现', repay: '还款' },
)

const types = {
  RECHARGE: '充值',
  WITHDRAW: '提现',
  ORDER_PAY_ESCROW: '订单冻结支付',
  ORDER_SETTLE_UNFREEZE: '订单解冻',
  ORDER_REFUND: '订单退款',
  OVERDRAFT_REPAY: '透支还款',
  OVERDRAFT_INTEREST: '逾期利息',
}

const transactionFilters = [
  { value: '', label: '全部' },
  ...Object.entries(types).map(([value, label]) => ({ value, label })),
]

const metrics = computed(() =>
  props.merchant
    ? [
        { key: 'principalBalance', label: balance.value?.principalBalance < 0 ? '钱包本金' : '可提现余额' },
        { key: 'frozenBalance', label: '待结算冻结货款' },
      ]
    : [
        { key: 'principalBalance', label: '可提现本金' },
        { key: 'bonusBalance', label: '消费奖励金' },
        { key: 'overdraftLimit', label: 'VIP 透支额度' },
        { key: 'usedOverdraft', label: '已用透支' },
        { key: 'accruedInterest', label: '待还利息' },
      ],
)
const balance = ref(null)
const rules = ref([])
const entries = ref([])
const page = ref(1)
const pageSize = 10
const total = ref(0)
const filter = ref('')
const action = ref('')
const actionPanel = ref(null)
let actionTrigger
const amount = ref('')
const card = ref('')
const requestNo = ref('')
const message = ref('')
const busy = ref(false)
const loading = ref(false)
const money = (value) => Number(value || 0).toFixed(2)
const availableBalance = computed(
  () =>
    balance.value?.availableBalance ??
    Number(balance.value?.principalBalance || 0) + Number(balance.value?.bonusBalance || 0),
)

const rewardRules = computed(() =>
  rules.value
    .filter((rule) => rule.kind === 'RECHARGE_REWARD' && rule.enabled)
    .sort((a, b) => b.thresholdAmount - a.thresholdAmount || b.id - a.id),
)

function rewardFor(value) {
  return rewardRules.value.find((rule) => Number(value) >= rule.thresholdAmount)?.rewardAmount || 0
}

const reward = computed(() => rewardFor(amount.value))
const rechargePlans = computed(() =>
  ['100', '500', '1000'].map((value) => {
    const bonus = rewardFor(value)
    return {
      value,
      label: '¥' + value,
      description: Number(bonus) > 0 ? '赠 ¥' + money(bonus) : '',
    }
  }),
)

function changeFilter(value) {
  filter.value = value
  return loadEntries(1)
}

function amountSign(direction) {
  if (direction === '收入') {
    return '+'
  }
  return direction === '支出' ? '−' : ''
}

const fees = computed(
  () =>
    rules.value
      .filter((rule) => rule.kind === 'WITHDRAW_FEE' && rule.enabled)
      .sort((a, b) => b.id - a.id)[0],
)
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
    const result = await api.transactions({
      page: target,
      pageSize,
      txType: filter.value || undefined,
    })
    if (current !== querySequence) {
      return
    }
    entries.value = result.records
    total.value = result.total
    page.value = target
  } catch (error) {
    if (current === querySequence) {
      message.value = error.message
    }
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

async function open(key, trigger) {
  actionTrigger = trigger
  action.value = key
  amount.value = ''
  card.value = ''
  const randomBytes = crypto.getRandomValues(new Uint8Array(16))
  requestNo.value = Array.from(randomBytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
  message.value = ''
  await nextTick()
  actionPanel.value?.focus({ preventScroll: true })
  actionPanel.value?.scrollIntoView?.({ block: 'nearest' })
}

function closePanel() {
  action.value = ''
  actionTrigger?.focus()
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
  grid-template-columns: minmax(0, 1fr);
  gap: 24px;
  min-width: 0;
}

.wallet-page h1,
.wallet-page h2,
.wallet-page p,
.metrics,
.metrics dd {
  margin: 0;
}

.wallet-page .eyebrow {
  margin-bottom: 6px;
}

.wallet-page h2 {
  font-size: 19px;
  letter-spacing: -0.025em;
}

.assets {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.18fr);
  gap: 20px;
}

.balance-card {
  position: relative;
  isolation: isolate;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 24px;
  padding: 26px;
  border-radius: var(--radius-card);
  background: var(--bg-espresso);
  color: var(--on-espresso);
  box-shadow: var(--shadow-card);
}

.balance-card::before,
.balance-card::after {
  position: absolute;
  z-index: -1;
  top: -85px;
  right: -155px;
  width: 290px;
  height: 290px;
  border: 1px solid rgba(245, 165, 36, 0.22);
  border-radius: 50%;
  content: '';
  pointer-events: none;
}

.balance-card::after {
  top: -64px;
  right: -170px;
}

.card-brand,
.card-detail,
.wallet-actions,
.form-actions,
.pagination,
.copy-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.card-brand {
  justify-content: space-between;
  color: var(--accent-amber);
}

.wordmark {
  color: var(--on-espresso);
  font-size: 19px;
  font-weight: 700;
  letter-spacing: -0.05em;
}

.vip-badge {
  padding: 4px 10px;
  border-radius: var(--radius-pill);
  background: var(--accent-amber-soft);
  font-size: 11px;
  font-weight: 700;
}

.card-balance p {
  color: rgba(250, 247, 242, 0.76);
  font-size: 13px;
}

.wallet-debt {
  color: var(--on-espresso);
  font-size: 13px;
  margin: 0;
}

.card-balance strong {
  display: block;
  margin-top: 6px;
  font-size: clamp(28px, 3.7vw, 46px);
  line-height: 1.15;
  overflow-wrap: anywhere;
}

.card-balance small {
  margin-right: 4px;
  font-size: 0.52em;
}

.wallet-actions button {
  min-height: 38px;
  padding: 6px 14px;
  border: 1px solid rgba(250, 247, 242, 0.22);
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--on-espresso);
  font: inherit;
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  transition: scale 180ms var(--spring);
}

.wallet-actions button.primary {
  border-color: transparent;
  background: var(--accent-amber);
  color: var(--on-amber);
}

.wallet-actions button:disabled {
  opacity: 0.55;
  cursor: wait;
}

.metrics {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.metrics > div {
  display: grid;
  align-content: center;
  gap: 8px;
  padding: 14px 18px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-control);
  background: var(--bg-surface);
}

.metrics > div:last-child:nth-child(odd) {
  grid-column: 1 / -1;
  grid-template-columns: 1fr auto;
  align-items: center;
  background: var(--bg-subtle);
}

.metrics dt,
.ledger th {
  color: var(--ink-muted);
  font-size: 13px;
  font-weight: 400;
}

.metrics dd {
  color: var(--ink-primary);
  font-size: 21px;
  font-weight: 700;
  overflow-wrap: anywhere;
}

.card-balance strong,
.metrics dd,
.ledger td,
.wallet-form input,
.preview,
.pagination {
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.02em;
}

.wallet-form,
.ledger {
  min-width: 0;
  padding: 24px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
}

.wallet-form {
  scroll-margin-top: 82px;
  scroll-margin-bottom: 86px;
}

.wallet-form form,
.ledger {
  display: grid;
  gap: 18px;
}

.wallet-form form {
  margin-top: 16px;
}

.form-fields {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
}

.form-fields label {
  display: grid;
  flex: 1 1 160px;
  gap: 7px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.form-fields input {
  width: 100%;
  min-height: 42px;
  padding: 8px 12px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-control);
  color: var(--ink-primary);
  background: var(--bg-surface);
  font: inherit;
}

.preview,
.wallet-notice {
  padding: 12px 16px;
  border-radius: var(--radius-control);
  background: var(--accent-amber-soft);
  color: var(--ink-primary);
  font-size: 14px;
}

.filter-scroll,
.ledger-scroll {
  min-width: 0;
  overflow-x: auto;
}

.ledger table {
  width: 100%;
  border-collapse: collapse;
  white-space: nowrap;
}

.ledger td,
.ledger th {
  padding: 12px 10px;
  border-bottom: 1px solid var(--border-hairline);
  text-align: left;
}

.ledger td {
  color: var(--ink-secondary);
  font-size: 14px;
}

.ledger .number {
  text-align: right;
}

.ledger td.entry-amount {
  color: var(--ink-primary);
  font-weight: 700;
}

.ledger td.income {
  color: var(--status-sage);
}

.copy-line {
  flex-wrap: nowrap;
}

.ledger-empty {
  padding: 35px 12px;
  border-top: 1px solid var(--border-hairline);
  color: var(--ink-muted);
  text-align: center;
}

.pagination {
  justify-content: flex-end;
}

.wallet-panel-enter-active {
  transition:
    transform 360ms var(--spring),
    opacity 220ms var(--ease-out);
}

.wallet-panel-enter-from {
  transform: translateY(-8px);
  opacity: 0;
}

@media (max-width: 810px) {
  .assets {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 620px) {
  .ledger table,
  .ledger tbody {
    display: block;
    white-space: normal;
  }

  .ledger thead {
    position: absolute;
    width: 1px;
    height: 1px;
    overflow: hidden;
    clip-path: inset(50%);
  }

  .ledger tr {
    display: grid;
    grid-template-columns: minmax(0, 1fr) auto;
    grid-template-areas: 'type amount' 'date direction' 'reference reference';
    gap: 4px 12px;
    padding: 14px 0;
    border-top: 1px solid var(--border-hairline);
  }

  .ledger td {
    padding: 0;
    border: 0;
  }

  .ledger .entry-name {
    grid-area: type;
    color: var(--ink-primary);
    font-weight: 600;
  }

  .ledger .entry-date {
    grid-area: date;
    color: var(--ink-muted);
    font-size: 13px;
  }

  .ledger .entry-amount {
    grid-area: amount;
    font-size: 16px;
  }

  .ledger .entry-direction {
    grid-area: direction;
    color: var(--ink-muted);
    font-size: 13px;
    text-align: right;
  }

  .ledger .entry-reference {
    grid-area: reference;
    padding-top: 3px;
    color: var(--ink-muted);
    font-size: 13px;
  }

  .copy-line {
    flex-wrap: wrap;
    overflow-wrap: anywhere;
  }
}

@media (max-width: 520px) {
  .wallet-page,
  .assets {
    gap: 16px;
  }

  .wallet-form,
  .ledger,
  .balance-card {
    padding: 18px;
  }

  .metrics > div {
    padding: 12px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .wallet-panel-enter-active,
  .wallet-actions button {
    transition: none;
  }
}
</style>
