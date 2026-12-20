<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import * as api from '../api/agent'
import { newRequestId } from '../utils/coupon'
import AppIcon from './ui/AppIcon.vue'
import AgentActionCard from './AgentActionCard.vue'

defineProps({ full: Boolean })
const emit = defineEmits(['close', 'ready'])
const route = useRoute()
const shopId = computed(() =>
  route.path.startsWith('/customer/shops/') ? Number(route.params.shopId) : null,
)
const sessionKey = 'agent-session'
let session = sessionStorage.getItem(sessionKey) || newRequestId()
sessionStorage.setItem(sessionKey, session)
const status = ref(null)
const messages = ref([])
const text = ref('')
const busy = ref(false)
const error = ref('')
const feed = ref(null)

onMounted(async () => {
  try {
    const [state, history] = await Promise.all([api.getAgentStatus(), api.getAgentHistory(session)])
    messages.value = history || []
    status.value = state
    emit('ready', state)
    await scrollToLast()
  } catch (cause) {
    error.value = cause.message
  }
})

async function scrollToLast() {
  await nextTick()
  if (feed.value) feed.value.scrollTop = feed.value.scrollHeight
}

async function send() {
  const question = text.value.trim()
  if (!question || busy.value || !status.value?.configured) return
  busy.value = true
  error.value = ''
  messages.value.push({ role: 'user', content: question })
  text.value = ''
  await scrollToLast()
  try {
    const data = { message: question }
    if (shopId.value) data.currentShopId = shopId.value
    const reply = await api.sendAgentMessage(session, data)
    messages.value.push({ ...reply, role: 'assistant', content: reply.reply })
  } catch (cause) {
    messages.value.pop()
    text.value = question
    error.value = cause.message
  } finally {
    busy.value = false
    await scrollToLast()
  }
}

async function reset() {
  if (busy.value) return
  busy.value = true
  try {
    await api.clearAgentSession(session)
    session = newRequestId()
    sessionStorage.setItem(sessionKey, session)
    messages.value = []
    text.value = ''
    error.value = ''
  } catch (cause) {
    error.value = cause.message
  } finally {
    busy.value = false
  }
}

function ask(prompt) {
  text.value = prompt
  send()
}
defineExpose({ ask })
</script>

<template>
  <section class="agent-chat" :class="{ full }" aria-label="点餐助手对话">
    <header class="agent-bar">
      <strong><AppIcon name="sparkle" :size="17" /> 点餐助手</strong>
      <span class="agent-status" :class="{ online: status?.configured }">{{ status?.model }}</span>
      <button type="button" title="新对话" aria-label="新对话" :disabled="busy" @click="reset">
        <AppIcon name="plus" :size="17" />
      </button>
      <RouterLink v-if="!full" to="/customer/assistant" title="展开全屏页" aria-label="展开全屏页">
        <AppIcon name="expand" :size="17" />
      </RouterLink>
      <button v-if="!full" type="button" aria-label="关闭" @click="$emit('close')">×</button>
    </header>
    <p v-if="status && !status.configured" class="agent-notice">
      尚未配置百炼 API Key，请在环境变量填入 DASHSCOPE_API_KEY 后开启 AI 实时推理
    </p>
    <small v-if="shopId" class="agent-notice">当前店铺上下文已关联</small>
    <div ref="feed" class="agent-feed" aria-live="polite">
      <section v-if="!messages.length" class="agent-intro">
        <small>CURATED CRAVINGS</small>
        <h2>今天想吃点什么？告诉我口味、忌口或预算</h2>
        <div v-if="!full" class="agent-prompts">
          <button v-for="prompt in status?.suggestedPrompts" :key="prompt" @click="ask(prompt)">
            {{ prompt }}
          </button>
        </div>
      </section>
      <article
        v-for="(message, index) in messages"
        :key="index"
        class="agent-bubble"
        :class="message.role"
      >
        <details v-if="message.toolTraces?.length">
          <summary>{{ message.toolTraces[0] }}</summary>
          <div v-for="(trace, step) in message.toolTraces" :key="step">{{ trace }}</div>
        </details>
        <p>{{ message.content }}</p>
        <AgentActionCard v-for="(card, i) in message.cards" :key="i" :card="card" />
      </article>
      <span v-if="busy" class="agent-loading" role="status" aria-label="正在处理"
        ><i /><i /><i
      /></span>
    </div>
    <p v-if="error" role="alert" class="agent-notice">{{ error }}</p>
    <form class="agent-compose" @submit.prevent="send">
      <textarea
        v-model="text"
        placeholder="告诉我你的口味或预算"
        aria-label="消息"
        maxlength="4000"
        rows="2"
        @keydown.enter.exact.prevent="!$event.isComposing && send()"
      />
      <button type="button" :disabled="busy || !status?.configured || !text.trim()" @click="send">
        发送
      </button>
    </form>
  </section>
</template>
