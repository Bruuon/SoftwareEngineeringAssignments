<template>
  <WorkspaceLayout :menu="menu" title="商家工作台" account-label="商家" />
</template>

<script setup>
import WorkspaceLayout from './WorkspaceLayout.vue'

const menu = [
  { to: '/merchant/analytics', label: '经营看板', icon: 'chart' },
  { to: '/merchant/shops', label: '店铺管理', icon: 'store' },
  { to: '/merchant/categories', label: '分类管理', icon: 'grid' },
  { to: '/merchant/dishes', label: '菜品管理', icon: 'utensils' },
  { to: '/merchant/setmeals', label: '套餐管理', icon: 'package' },
  { to: '/merchant/orders', label: '订单明细', icon: 'orders' },
  { to: '/merchant/coupons', label: '店铺红包', icon: 'ticket' },
  { to: '/merchant/wallet', label: '店铺钱包', icon: 'wallet' },
]
</script>
