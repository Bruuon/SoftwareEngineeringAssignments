<template>
  <div class="session-actions">
    <span class="account-pill" :title="account">
      <AppIcon name="user" :size="15" />
      <span>{{ account }}</span>
    </span>
    <button type="button" class="logout" title="退出登录" aria-label="退出登录" @click="logout">
      <AppIcon name="logout" :size="17" />
    </button>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from './AppIcon.vue'

const props = defineProps({
  fallback: { type: String, required: true },
  loginPath: { type: String, default: '/login' },
})

const router = useRouter()
const account = JSON.parse(sessionStorage.getItem('loginUser') || 'null')?.account || props.fallback

function logout() {
  sessionStorage.removeItem('loginUser')
  ElMessage.success('已退出登录')
  router.push(props.loginPath)
}
</script>

<style scoped>
.session-actions,
.account-pill,
.logout {
  display: inline-flex;
  align-items: center;
}

.session-actions {
  gap: 6px;
}

.account-pill {
  gap: 7px;
  min-height: 34px;
  padding: 0 12px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
  color: var(--ink-secondary);
  font-size: 13px;
}

.account-pill > span {
  max-width: clamp(4em, 8vw, 11em);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.logout {
  justify-content: center;
  width: 34px;
  height: 34px;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: var(--ink-secondary);
}

.logout:hover {
  background: var(--rail-bg);
}
</style>
