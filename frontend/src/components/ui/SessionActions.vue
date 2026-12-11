<template>
  <div class="session-actions">
    <span class="account-pill" :title="account">
      <AppIcon name="user" :size="15" />
      <span>{{ account }}</span>
    </span>
    <button
      type="button"
      class="session-icon-btn"
      title="修改密码"
      aria-label="修改密码"
      @click="passwordDialogVisible = true"
    >
      <AppIcon name="lock" :size="16" />
    </button>
    <button
      type="button"
      class="session-icon-btn logout"
      title="退出登录"
      aria-label="退出登录"
      @click="logout"
    >
      <AppIcon name="logout" :size="17" />
    </button>
    <ChangePasswordDialog v-model="passwordDialogVisible" :login-path="loginPath" />
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from './AppIcon.vue'
import ChangePasswordDialog from './ChangePasswordDialog.vue'

const props = defineProps({
  fallback: { type: String, required: true },
  loginPath: { type: String, default: '/login' },
})

const router = useRouter()
const account = JSON.parse(sessionStorage.getItem('loginUser') || 'null')?.account || props.fallback
const passwordDialogVisible = ref(false)

function logout() {
  sessionStorage.removeItem('loginUser')
  ElMessage.success('已退出登录')
  router.push(props.loginPath)
}
</script>

<style scoped>
.session-actions,
.account-pill,
.session-icon-btn {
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

.session-icon-btn {
  justify-content: center;
  width: 34px;
  height: 34px;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: var(--ink-secondary);
  cursor: pointer;
}

.session-icon-btn:hover {
  background: var(--rail-bg);
}
</style>
