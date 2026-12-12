<template>
  <div class="customer-page profile-center">
    <section class="profile-hero" aria-label="个人信息概览">
      <div class="profile-identity">
        <div class="profile-avatar" aria-hidden="true">
          <span>{{ avatarInitial }}</span>
        </div>
        <div class="profile-meta">
          <span class="eyebrow">PERSONAL CENTER</span>
          <div class="profile-title-row">
            <h1>{{ displayName }}</h1>
            <span v-if="genderLabel" class="gender-badge">{{ genderLabel }}</span>
          </div>
          <p class="profile-phone numeric">
            绑定手机 · {{ profile.phone || fallbackAccount || '未绑定' }}
          </p>
        </div>
      </div>

      <div class="profile-quick-actions">
        <button type="button" class="hero-btn" @click="switchToAccountEdit">
          <AppIcon name="user" :size="15" />
          编辑资料
        </button>
        <button type="button" class="hero-btn primary" @click="passwordDialogVisible = true">
          <AppIcon name="lock" :size="15" />
          修改密码
        </button>
      </div>
    </section>

    <div class="profile-nav-bar">
      <MomentsLeafTabs
        v-model="activeTab"
        :options="tabOptions"
        aria-label="个人中心功能分区"
      />
    </div>

    <div class="profile-section-body">
      <div v-if="activeTab === 'wallet'" class="embedded-module">
        <WalletPanel />
      </div>

      <div v-else-if="activeTab === 'coupons'" class="embedded-module">
        <CouponView />
      </div>

      <div v-else-if="activeTab === 'points'" class="embedded-module">
        <PointView />
      </div>

      <div v-else-if="activeTab === 'point-mall'" class="embedded-module">
        <PointMallView />
      </div>

      <div v-else-if="activeTab === 'address'" class="embedded-module embedded-address">
        <AddressView />
      </div>

      <div v-else-if="activeTab === 'account'" class="account-grid">
        <section class="panel account-card">
          <div class="section-head">
            <div>
              <h2>个人资料</h2>
              <p class="meta">更新你的展示昵称与性别信息</p>
            </div>
          </div>

          <form class="profile-form" @submit.prevent="handleSaveProfile">
            <label class="field-group">
              <span class="field-label">绑定手机号</span>
              <input
                type="text"
                class="text-control readonly numeric"
                :value="profile.phone || fallbackAccount"
                disabled
                aria-label="绑定手机号"
              />
            </label>

            <label class="field-group">
              <span class="field-label">昵称</span>
              <input
                ref="nicknameInputRef"
                v-model="editForm.nickname"
                type="text"
                class="text-control"
                maxlength="32"
                placeholder="请输入你的昵称"
                aria-label="昵称"
              />
            </label>

            <div class="field-group">
              <span class="field-label">性别</span>
              <div class="gender-group" role="radiogroup" aria-label="性别">
                <button
                  v-for="opt in genderOptions"
                  :key="opt.value"
                  type="button"
                  role="radio"
                  class="gender-pill"
                  :aria-checked="editForm.gender === opt.value"
                  :class="{ active: editForm.gender === opt.value }"
                  @click="editForm.gender = opt.value"
                >
                  {{ opt.label }}
                </button>
              </div>
            </div>

            <div class="form-actions">
              <button
                type="submit"
                class="action primary"
                :disabled="savingProfile"
                @click.prevent="handleSaveProfile"
              >
                {{ savingProfile ? '正在保存...' : '保存资料' }}
              </button>
            </div>
          </form>
        </section>

        <section class="panel security-card">
          <div class="section-head">
            <div>
              <h2>账号与安全</h2>
              <p class="meta">管理登录凭证与当前会话状态</p>
            </div>
          </div>

          <div class="security-items">
            <div class="security-row">
              <div>
                <h3>登录密码</h3>
                <p class="meta">定期更换密码可保障账户与钱包余额安全</p>
              </div>
              <button type="button" class="action" @click="passwordDialogVisible = true">
                <AppIcon name="lock" :size="15" />
                修改密码
              </button>
            </div>

            <div class="security-row">
              <div>
                <h3>退出当前账号</h3>
                <p class="meta">退出后将清除本机登录状态并返回登录页</p>
              </div>
              <button type="button" class="action danger-action" @click="handleLogout">
                <AppIcon name="logout" :size="15" />
                退出登录
              </button>
            </div>
          </div>
        </section>
      </div>
    </div>

    <ChangePasswordDialog v-model="passwordDialogVisible" login-path="/login" />
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getCurrentUser, updateCurrentUser } from '../../api/user'
import MomentsLeafTabs from '../../components/moments/MomentsLeafTabs.vue'
import AppIcon from '../../components/ui/AppIcon.vue'
import ChangePasswordDialog from '../../components/ui/ChangePasswordDialog.vue'
import WalletPanel from '../../components/WalletPanel.vue'
import AddressView from './AddressView.vue'
import CouponView from './CouponView.vue'
import PointView from './PointView.vue'
import PointMallView from './PointMallView.vue'
import './customer.css'

const route = useRoute()
const router = useRouter()
const fallbackAccount =
  JSON.parse(sessionStorage.getItem('loginUser') || 'null')?.account || ''

const tabOptions = [
  { value: 'wallet', label: '我的钱包' },
  { value: 'coupons', label: '我的红包' },
  { value: 'points', label: '我的积分' },
  { value: 'point-mall', label: '积分商城' },
  { value: 'address', label: '收货地址' },
  { value: 'account', label: '个人资料' },
]
const validTabs = new Set(tabOptions.map((item) => item.value))

function resolveInitialTab() {
  const queryTab = route.query.tab
  return validTabs.has(queryTab) ? queryTab : 'wallet'
}

const activeTab = ref(resolveInitialTab())
const passwordDialogVisible = ref(false)
const savingProfile = ref(false)
const nicknameInputRef = ref(null)

const profile = reactive({
  id: null,
  phone: '',
  nickname: '',
  gender: 0,
  avatar: '',
})

const editForm = reactive({
  nickname: '',
  gender: 0,
})

const genderOptions = [
  { value: 0, label: '保密' },
  { value: 1, label: '男' },
  { value: 2, label: '女' },
]

const displayName = computed(() => profile.nickname || fallbackAccount || '顾客')
const avatarInitial = computed(() => displayName.value.trim().slice(0, 1).toUpperCase() || '顾')
const genderLabel = computed(() => {
  if (profile.gender === 1) return '男'
  if (profile.gender === 2) return '女'
  return ''
})

watch(activeTab, (tab) => {
  const currentQuery = route.query
  if (currentQuery.tab !== tab) {
    router.replace({ path: '/customer/profile', query: { ...currentQuery, tab } }).catch(() => {})
  }
})

async function loadProfile() {
  try {
    const data = await getCurrentUser()
    if (data) {
      profile.id = data.id ?? null
      profile.phone = data.phone || fallbackAccount
      profile.nickname = data.nickname || ''
      profile.gender = data.gender ?? 0
      profile.avatar = data.avatar || ''

      editForm.nickname = profile.nickname
      editForm.gender = profile.gender
    }
  } catch {
    profile.phone = fallbackAccount
  }
}

async function switchToAccountEdit() {
  activeTab.value = 'account'
  await nextTick()
  nicknameInputRef.value?.focus?.()
}

async function handleSaveProfile() {
  const trimmed = editForm.nickname.trim()
  if (!trimmed) {
    ElMessage.error('昵称不能为空')
    return
  }
  if (savingProfile.value) {
    return
  }

  savingProfile.value = true
  try {
    await updateCurrentUser({
      nickname: trimmed,
      gender: editForm.gender,
    })
    profile.nickname = trimmed
    profile.gender = editForm.gender
    ElMessage.success('个人资料已更新')
  } catch {
    // 错误已由请求拦截器统一提示
  } finally {
    savingProfile.value = false
  }
}

function handleLogout() {
  sessionStorage.removeItem('loginUser')
  ElMessage.success('已退出登录')
  router.push('/login')
}

onMounted(loadProfile)
</script>

<style scoped>
.profile-hero {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 26px 30px;
  border-radius: 24px;
  background: var(--bg-espresso);
  color: var(--on-espresso);
}

.profile-identity {
  display: flex;
  align-items: center;
  gap: 18px;
  min-width: 0;
}

.profile-avatar {
  display: grid;
  flex: none;
  place-items: center;
  width: 64px;
  height: 64px;
  border-radius: 50%;
  background: var(--accent-amber);
  color: var(--on-amber);
  font-size: 26px;
  font-weight: 700;
  box-shadow: 0 6px 18px rgba(0, 0, 0, 0.22);
}

.profile-meta .eyebrow {
  display: block;
  margin-bottom: 4px;
  color: var(--accent-amber);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.12em;
}

.profile-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.profile-title-row h1 {
  color: var(--on-espresso);
  font-size: clamp(22px, 2.8vw, 28px);
  font-weight: 700;
  letter-spacing: -0.03em;
}

.gender-badge {
  padding: 2px 9px;
  border-radius: var(--radius-pill);
  background: rgba(255, 255, 255, 0.14);
  font-size: 12px;
  font-weight: 600;
}

.profile-phone {
  margin-top: 5px;
  color: rgba(250, 247, 242, 0.76);
  font-size: 13px;
}

.profile-quick-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.hero-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  min-height: 38px;
  padding: 0 16px;
  border: 1px solid rgba(250, 247, 242, 0.28);
  border-radius: var(--radius-pill);
  background: rgba(250, 247, 242, 0.08);
  color: var(--on-espresso);
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 160ms ease;
}

.hero-btn:hover {
  background: rgba(250, 247, 242, 0.16);
}

.hero-btn.primary {
  border-color: transparent;
  background: var(--accent-amber);
  color: var(--on-amber);
  font-weight: 700;
}

.hero-btn.primary:hover {
  background: var(--accent-amber-hover);
}

.profile-nav-bar {
  display: flex;
  align-items: center;
  margin: 22px 0 24px;
}

.embedded-address :deep(.header .el-button) {
  display: none;
}

.account-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(360px, 100%), 1fr));
  gap: 20px;
  align-items: start;
}

.profile-form {
  display: grid;
  gap: 18px;
}

.field-group {
  display: grid;
  gap: 8px;
}

.field-label {
  color: var(--ink-secondary);
  font-size: 13px;
  font-weight: 600;
}

.text-control {
  width: 100%;
  height: 44px;
  padding: 0 14px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-control);
  background: var(--bg-surface);
  color: var(--ink-primary);
  font: inherit;
  font-size: 14px;
  outline: none;
}

.text-control:focus {
  border-color: var(--bg-espresso);
  box-shadow: 0 0 0 2px var(--accent-amber-soft);
}

.text-control.readonly {
  background: var(--bg-subtle);
  color: var(--ink-muted);
  cursor: not-allowed;
}

.gender-group {
  display: flex;
  gap: 8px;
}

.gender-pill {
  min-width: 72px;
  height: 38px;
  padding: 0 16px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
  color: var(--ink-secondary);
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.gender-pill.active {
  border-color: transparent;
  background: var(--bg-espresso);
  color: var(--on-espresso);
}

.form-actions {
  margin-top: 4px;
}

.security-items {
  display: grid;
  gap: 16px;
}

.security-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 16px 0;
  border-top: 1px solid var(--border-hairline);
}

.security-row:first-child {
  padding-top: 4px;
  border-top: 0;
}

.danger-action {
  color: var(--status-clay);
  border-color: rgba(181, 82, 62, 0.35);
}

@media (max-width: 640px) {
  .profile-hero {
    padding: 20px;
  }

  .profile-quick-actions {
    width: 100%;
  }

  .hero-btn {
    flex: 1;
    justify-content: center;
  }
}
</style>
