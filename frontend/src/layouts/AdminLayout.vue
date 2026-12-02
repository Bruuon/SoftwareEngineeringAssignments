<template>
  <div class="admin-layout">
    <aside class="sidebar">
      <div class="logo">
        <span class="logo-icon">🛡️</span>
        <span class="logo-text">管理端</span>
      </div>

      <nav class="menu">
        <router-link to="/admin/merchants" class="menu-item" active-class="active">
          <span class="icon">👤</span>
          <span>商家审核</span>
        </router-link>
        <router-link to="/admin/shops" class="menu-item" active-class="active">
          <span class="icon">🏪</span>
          <span>店铺审核</span>
        </router-link>
        <router-link to="/admin/accounts" class="menu-item" active-class="active">
          <span class="icon">⚙️</span>
          <span>账号治理</span>
        </router-link>
        <router-link to="/admin/coupon-templates" class="menu-item" active-class="active">
          <span class="icon">🧧</span>
          <span>红包模板</span>
        </router-link>
        <router-link to="/admin/wallet-rules" class="menu-item" active-class="active">
          <span class="icon">💰</span>
          <span>钱包规则</span>
        </router-link>
      </nav>
    </aside>

    <main class="main">
      <header class="topbar">
        <h2>{{ pageTitle }}</h2>
        <div class="user-area">
          <span>{{ username }}</span>
          <el-button link @click="handleLogout">退出</el-button>
        </div>
      </header>

      <div class="content">
        <router-view />
      </div>
    </main>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

const route = useRoute()
const router = useRouter()

const pageTitle = computed(() => {
  const map = {
    '/admin/wallet-rules': '钱包规则',
    '/admin/merchants': '商家审核',
    '/admin/shops': '店铺审核',
    '/admin/accounts': '账号治理',
    '/admin/coupon-templates': '红包模板'
  }
  return map[route.path] || '管理端'
})

const username = computed(() => {
  const u = sessionStorage.getItem('loginUser')
  return u ? JSON.parse(u).account || '管理员' : '管理员'
})

const handleLogout = () => {
  sessionStorage.removeItem('loginUser')
  ElMessage.success('已退出登录')
  router.push('/admin/login')
}
</script>

<style scoped>
.admin-layout {
  display: flex;
  min-height: 100vh;
  background: var(--app-bg);
}
.sidebar {
  width: 216px;
  background: #202634;
  color: #fff;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  position: sticky;
  top: 0;
  height: 100vh;
}
.logo {
  padding: 22px 18px;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: bold;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}
.logo-icon {
  font-size: 24px;
}
.menu {
  flex: 1;
  padding: 14px 10px;
  overflow-y: auto;
}
.menu-item {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 12px 14px;
  color: #c8ced8;
  text-decoration: none;
  font-size: 14px;
  border-radius: 10px;
  transition: all 0.2s;
}
.menu-item:hover {
  background: #303746;
  color: #fff;
}
.menu-item.active {
  background: #ffc928;
  color: #2b2f3a;
  font-weight: bold;
  box-shadow: 0 8px 18px rgba(246, 177, 0, 0.2);
}
.icon {
  font-size: 16px;
}
.main {
  flex: 1;
  display: flex;
  flex-direction: column;
  background: var(--app-bg);
  min-width: 0;
  min-height: 100vh;
}
.topbar {
  min-height: 66px;
  background: #fff;
  border-bottom: 1px solid var(--app-border);
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 28px;
  flex-shrink: 0;
  position: sticky;
  top: 0;
  z-index: 10;
}
.topbar h2 {
  margin: 0;
  font-size: 20px;
  color: var(--app-text);
}
.user-area {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 14px;
}
.content {
  flex: 1;
  width: 100%;
  max-width: 1260px;
  padding: 28px;
  margin: 0 auto;
  overflow-y: auto;
}
:deep(.el-card) {
  border-radius: var(--app-radius);
}

@media (max-width: 768px) {
  .admin-layout {
    display: block;
  }

  .sidebar {
    position: sticky;
    top: 0;
    width: 100%;
    height: auto;
    z-index: 20;
  }

  .logo {
    padding: 14px 16px 10px;
  }

  .menu {
    display: flex;
    gap: 8px;
    padding: 0 12px 12px;
    overflow-x: auto;
  }

  .menu-item {
    flex: 0 0 auto;
    padding: 9px 12px;
    white-space: nowrap;
  }

  .topbar {
    min-height: 58px;
    padding: 0 16px;
  }

  .topbar h2 {
    font-size: 18px;
  }

  .content {
    padding: 16px;
  }
}
</style>
