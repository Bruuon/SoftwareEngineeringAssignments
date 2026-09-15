<template>
  <div class="merchant-layout">
    <aside class="sidebar">
      <div class="logo">
        <span class="logo-icon">🍜</span>
        <span class="logo-text">eleme-lite</span>
      </div>

      <nav class="menu">
        <router-link to="/merchant/shops" class="menu-item" active-class="active">
          <span class="icon">🏪</span>
          <span>店铺管理</span>
        </router-link>
        <router-link to="/merchant/categories" class="menu-item" active-class="active">
          <span class="icon">📂</span>
          <span>分类管理</span>
        </router-link>
        <router-link to="/merchant/dishes" class="menu-item" active-class="active">
          <span class="icon">🍽️</span>
          <span>菜品管理</span>
        </router-link>
        <router-link to="/merchant/setmeals" class="menu-item" active-class="active">
          <span class="icon">🍱</span>
          <span>套餐管理</span>
        </router-link>
        <router-link to="/merchant/orders" class="menu-item" active-class="active">
          <span class="icon">📋</span>
          <span>订单明细</span>
        </router-link>
        <router-link to="/merchant/coupons" class="menu-item" active-class="active">
          <span class="icon">🧧</span>
          <span>店铺红包</span>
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
    '/merchant/shops': '店铺管理',
    '/merchant/categories': '分类管理',
    '/merchant/dishes': '菜品管理',
    '/merchant/setmeals': '套餐管理',
    '/merchant/orders': '订单明细',
    '/merchant/coupons': '店铺红包'
  }
  return map[route.path] || '商家端'
})

const username = computed(() => {
  const u = sessionStorage.getItem('loginUser')
  return u ? JSON.parse(u).account || '商家' : '商家'
})

const handleLogout = () => {
  sessionStorage.removeItem('loginUser')
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<style scoped>
.merchant-layout {
  display: flex;
  min-height: 100vh;
}

.sidebar {
  width: 200px;
  background: #2b2f3a;
  color: #fff;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  position: sticky;
  top: 0;
  height: 100vh;
}

.logo {
  padding: 20px 16px;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: bold;
  border-bottom: 1px solid #3a3f4b;
  flex-shrink: 0;
}
.logo-icon {
  font-size: 24px;
}

.menu {
  flex: 1;
  padding: 12px 0;
  overflow-y: auto;
}

.menu-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 20px;
  color: #c0c4cc;
  text-decoration: none;
  font-size: 14px;
  transition: all 0.2s;
}
.menu-item:hover {
  background: #3a3f4b;
  color: #fff;
}
.menu-item.active {
  background: #ffc200;
  color: #2b2f3a;
  font-weight: bold;
}
.icon {
  font-size: 16px;
}

.main {
  flex: 1;
  display: flex;
  flex-direction: column;
  background: #f6f7f9;
  min-width: 0;
  min-height: 100vh;
}

.topbar {
  height: 60px;
  background: #fff;
  border-bottom: 1px solid #e8e8e8;
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 24px;
  flex-shrink: 0;
  position: sticky;
  top: 0;
  z-index: 10;
}
.topbar h2 {
  margin: 0;
  font-size: 18px;
}
.user-area {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 14px;
}

.content {
  flex: 1;
  padding: 24px;
  overflow-y: auto;
}

:deep(.el-card) {
  border-radius: 8px;
}
</style>