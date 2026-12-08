<template>
  <div class="customer-page">
    <div class="header">
      <div>
        <span class="eyebrow">CUSTOMER HOME</span>
        <h1>顾客中心</h1>
      </div>
      <button type="button" class="action" @click="handleLogout">退出登录</button>
    </div>
    <div class="entries">
      <router-link v-for="entry in entries" :key="entry.path" :to="entry.path" class="panel entry">
        <span class="entry-icon"><AppIcon :name="entry.icon" :size="23" /></span>
        <div>
          <h2>{{ entry.title }}</h2>
          <p class="meta">{{ entry.description }}</p>
        </div>
        <AppIcon name="arrow-right" :size="18" />
      </router-link>
    </div>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from '../../components/ui/AppIcon.vue'
import './customer.css'

const entries = [
  { path: '/customer/shops', title: '浏览店铺', description: '查看平台内所有店铺', icon: 'store' },
  { path: '/customer/cart', title: '我的购物车', description: '查看已加入的商品', icon: 'bag' },
  {
    path: '/customer/orders',
    title: '我的订单',
    description: '查看订单和支付状态',
    icon: 'orders',
  },
  {
    path: '/customer/wallet',
    title: '我的钱包',
    description: '查看余额和交易记录',
    icon: 'wallet',
  },
  { path: '/customer/coupons', title: '我的红包', description: '查看可用红包', icon: 'ticket' },
  {
    path: '/customer/address',
    title: '收货地址',
    description: '管理我的收货地址',
    icon: 'map-pin',
  },
]
const router = useRouter()

function handleLogout() {
  sessionStorage.removeItem('loginUser')
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<style scoped>
.entries {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(300px, 100%), 1fr));
  gap: 16px;
}

.entry {
  display: grid;
  align-items: center;
  grid-template-columns: auto minmax(0, 1fr) auto;
  gap: 14px;
  text-decoration: none;
  color: inherit;
}

.entry-icon {
  display: grid;
  place-items: center;
  width: 45px;
  height: 45px;
  border-radius: var(--radius-control);
  background: var(--bg-subtle);
}
</style>
