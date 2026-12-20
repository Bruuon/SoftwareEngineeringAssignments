<script setup>
import { ref } from 'vue'
import AppIcon from './ui/AppIcon.vue'
import AgentConversation from './AgentConversation.vue'
import '../assets/agent.css'

const open = ref(false)
</script>

<template>
  <aside class="agent-dock">
    <AgentConversation v-if="open" @close="open = false" />
    <button
      v-else
      class="agent-launch"
      type="button"
      aria-label="点餐助手"
      title="点餐助手"
      @click="open = true"
    >
      <AppIcon name="sparkle" :size="18" />
      <span class="agent-launch-label">点餐助手</span>
    </button>
  </aside>
</template>
