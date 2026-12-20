<template>
  <div class="workspace-page alert-admin">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Platform admin</p>
        <h1>接口告警</h1>
      </div>
      <button
        data-action="evaluate"
        class="el-button el-button--primary"
        :disabled="busy"
        @click="evaluate"
      >
        立即评估
      </button>
    </header>
    <p v-if="message" class="feedback" role="status">{{ message }}</p>

    <section class="overview">
      <article>
        <span>告警总数</span>
        <strong data-stat="total">{{ overview.total }}</strong>
      </article>
      <article>
        <span>待处理</span>
        <strong data-stat="open">{{ overview.open }}</strong>
      </article>
      <article>
        <span>已确认</span>
        <strong data-stat="acknowledged">{{ overview.acknowledged }}</strong>
      </article>
    </section>

    <section>
      <h2>{{ editing === null ? '新增规则' : '编辑规则' }}</h2>
      <form class="rule-fields" data-form="rule" @submit.prevent="save">
        <label>
          规则名称
          <input v-model="form.name" name="name" placeholder="下单接口错误率" required />
        </label>
        <label>
          指标
          <select v-model="form.metric" name="metric">
            <option v-for="(title, key) in metrics" :key="key" :value="key">{{ title }}</option>
          </select>
        </label>
        <label>
          接口路径
          <input v-model="form.endpointPattern" name="endpointPattern" placeholder="/api/v1/orders/**" />
        </label>
        <label>
          阈值
          <input v-model.number="form.threshold" name="threshold" type="number" min="0" step="0.01" required />
        </label>
        <label>
          窗口（秒）
          <input v-model.number="form.windowSeconds" name="windowSeconds" type="number" min="10" max="3600" required />
        </label>
        <label>
          静默（秒）
          <input v-model.number="form.silenceSeconds" name="silenceSeconds" type="number" min="0" required />
        </label>
        <label>
          级别
          <select v-model="form.severity" name="severity">
            <option v-for="(title, key) in severities" :key="key" :value="key">{{ title }}</option>
          </select>
        </label>
        <label>
          通知渠道
          <input v-model="form.channels" name="channels" placeholder="LOG,WEBHOOK" />
        </label>
        <button class="el-button el-button--primary" :disabled="busy">保存规则</button>
        <button v-if="editing !== null" type="button" class="el-button" @click="reset">
          取消编辑
        </button>
      </form>
    </section>

    <section>
      <h2>规则列表</h2>
      <div class="table-scroll">
        <table>
          <thead>
            <tr>
              <th scope="col">名称</th>
              <th scope="col">指标</th>
              <th scope="col">接口</th>
              <th scope="col">阈值</th>
              <th scope="col">窗口</th>
              <th scope="col">渠道</th>
              <th scope="col">状态</th>
              <th scope="col">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="rule in rules" :key="rule.id">
              <td data-label="名称">{{ rule.name }}</td>
              <td data-label="指标">{{ metrics[rule.metric] || rule.metric }}</td>
              <td data-label="接口">{{ rule.endpointPattern }}</td>
              <td data-label="阈值">{{ rule.threshold }}</td>
              <td data-label="窗口">{{ rule.windowSeconds }} 秒</td>
              <td data-label="渠道">{{ rule.channels }}</td>
              <td data-label="状态">
                <MomentsInkSwitch
                  as-button
                  data-action="toggle-rule"
                  :model-value="rule.enabled"
                  :aria-label="rule.name + '启用状态'"
                  :disabled="busy"
                  @change="toggle(rule)"
                  >{{ rule.enabled ? '启用' : '停用' }}</MomentsInkSwitch
                >
              </td>
              <td data-label="操作">
                <button data-action="edit-rule" class="el-button" @click="edit(rule)">编辑</button>
                <button data-action="remove-rule" class="el-button" @click="remove(rule)">删除</button>
              </td>
            </tr>
            <tr v-if="rules.length === 0">
              <td colspan="8">暂无规则</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <section>
      <div class="section-head">
        <h2>告警事件</h2>
        <label class="inline-filter">
          级别
          <select v-model="severity" name="severity" @change="loadEvents(1)">
            <option value="">全部</option>
            <option v-for="(title, key) in severities" :key="key" :value="key">{{ title }}</option>
          </select>
        </label>
      </div>
      <div class="table-scroll">
        <table>
          <thead>
            <tr>
              <th scope="col">级别</th>
              <th scope="col">规则</th>
              <th scope="col">接口</th>
              <th scope="col">详情</th>
              <th scope="col">状态</th>
              <th scope="col">通知</th>
              <th scope="col">时间</th>
              <th scope="col">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="event in events" :key="event.id">
              <td data-label="级别">
                <span class="severity" :data-severity="event.severity">{{
                  severities[event.severity] || event.severity
                }}</span>
              </td>
              <td data-label="规则">{{ event.ruleName }}</td>
              <td data-label="接口">{{ event.endpoint }}</td>
              <td data-label="详情">{{ event.message }}</td>
              <td data-label="状态">{{ event.status === 'ACKED' ? '已确认' : '待处理' }}</td>
              <td data-label="通知">{{ event.notified ? '已推送' : '未推送' }}</td>
              <td data-label="时间">{{ time(event.createdAt) }}</td>
              <td data-label="操作">
                <button
                  v-if="event.status !== 'ACKED'"
                  data-action="ack"
                  class="el-button"
                  :disabled="busy"
                  @click="ack(event)"
                >
                  确认
                </button>
              </td>
            </tr>
            <tr v-if="events.length === 0">
              <td colspan="8">暂无告警</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-if="total > pageSize" class="rule-pages">
        <button class="el-button" :disabled="page === 1" @click="loadEvents(page - 1)">上一页</button>
        第 {{ page }} 页
        <button class="el-button" :disabled="page * pageSize >= total" @click="loadEvents(page + 1)">
          下一页
        </button>
      </div>
    </section>
  </div>
</template>

<script setup>
import MomentsInkSwitch from '@/components/moments/MomentsInkSwitch.vue'
import { onMounted, reactive, ref } from 'vue'
import * as api from '../../api/alert'

const metrics = {
  ERROR_RATE: '错误率（%）',
  AVG_LATENCY: '平均响应时间（ms）',
  ERROR_COUNT: '错误数（次）',
  REQUEST_COUNT: '请求数（次）',
}
const severities = { WARNING: '警告', CRITICAL: '严重' }
const initial = () => ({
  name: '',
  metric: 'ERROR_RATE',
  endpointPattern: '/**',
  threshold: 5,
  windowSeconds: 60,
  silenceSeconds: 300,
  severity: 'WARNING',
  channels: 'LOG',
  enabled: true,
})
const form = reactive(initial())
const editing = ref(null)
const rules = ref([])
const events = ref([])
const overview = ref({ total: 0, open: 0, acknowledged: 0, latest: [] })
const severity = ref('')
const message = ref('')
const busy = ref(false)
const page = ref(1)
const total = ref(0)
const pageSize = 10

const time = (value) => (value ? String(value).replace('T', ' ').slice(0, 19) : '')

function reset() {
  editing.value = null
  Object.assign(form, initial())
}

function edit(rule) {
  reset()
  editing.value = rule.id
  form.name = rule.name
  form.metric = rule.metric
  form.endpointPattern = rule.endpointPattern
  form.threshold = rule.threshold
  form.windowSeconds = rule.windowSeconds
  form.silenceSeconds = rule.silenceSeconds
  form.severity = rule.severity
  form.channels = rule.channels
  form.enabled = rule.enabled
}

async function loadEvents(number) {
  try {
    const result = await api.listEvents({
      page: number,
      pageSize,
      severity: severity.value || undefined,
    })
    page.value = number
    total.value = result.total
    events.value = result.records
  } catch (error) {
    message.value = error.message
  }
}

async function refresh() {
  rules.value = await api.getRules()
  overview.value = await api.getOverview()
  await loadEvents(page.value)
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
  const data = {
    name: form.name,
    metric: form.metric,
    endpointPattern: form.endpointPattern,
    threshold: Number(form.threshold),
    windowSeconds: Number(form.windowSeconds),
    silenceSeconds: Number(form.silenceSeconds),
    severity: form.severity,
    channels: form.channels,
    enabled: form.enabled,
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

const remove = (rule) => apply(() => api.removeRule(rule.id), '规则已删除')
const ack = (event) => apply(() => api.ackEvent(event.id), '告警已确认')

async function evaluate() {
  if (busy.value) {
    return
  }
  busy.value = true
  try {
    const raised = await api.evaluateNow()
    await refresh()
    message.value = `本次评估新增 ${raised} 条告警`
  } catch (error) {
    message.value = error.message
  } finally {
    busy.value = false
  }
}

onMounted(() =>
  refresh().catch((error) => {
    message.value = error.message
  }),
)
</script>

<style src="../../assets/workspace-pages.css"></style>

<style scoped>
.alert-admin section {
  min-width: 0;
  padding: 24px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
}

.alert-admin h2 {
  margin: 0 0 16px;
  font-size: 18px;
}

.overview {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 16px;
  padding: 0;
  border: 0;
  box-shadow: none;
  background: transparent;
}

.overview article {
  display: grid;
  gap: 6px;
  padding: 18px 20px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
}

.overview span {
  color: var(--ink-muted);
  font-size: 13px;
}

.overview strong {
  font-size: 26px;
  font-variant-numeric: tabular-nums;
}

.rule-fields,
.section-head,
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

.inline-filter {
  grid-auto-flow: column;
  align-items: center;
}

select,
input {
  max-width: 180px;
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
  max-width: 100%;
}

table {
  width: 100%;
  border-collapse: collapse;
  font-variant-numeric: tabular-nums;
}

td,
th {
  padding: 12px 8px;
  text-align: left;
  border-bottom: 1px solid var(--border-hairline);
  vertical-align: middle;
}

th,
td[data-label='阈值'],
td[data-label='窗口'],
td[data-label='状态'],
td[data-label='级别'],
td[data-label='通知'],
td[data-label='时间'],
td[data-label='操作'] {
  white-space: nowrap;
}

td[data-label='名称'],
td[data-label='指标'],
td[data-label='接口'],
td[data-label='渠道'],
td[data-label='规则'],
td[data-label='详情'] {
  overflow-wrap: anywhere;
}

td[data-label='操作'] .el-button + .el-button {
  margin-left: 6px;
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

.severity {
  padding: 3px 10px;
  border-radius: 999px;
  background: var(--accent-amber-soft);
  color: var(--ink-primary);
  font-size: 13px;
}

.severity[data-severity='CRITICAL'] {
  background: var(--status-clay-bg);
  color: var(--status-clay);
  font-weight: 600;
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
  .alert-admin section {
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
}
</style>
