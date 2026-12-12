<template>
  <WorkspaceLayout :menu="menu" title="平台管理" account-label="管理员" login-path="/admin/login" />
</template>

<script setup>
import WorkspaceLayout from './WorkspaceLayout.vue'

const menu = [
  { to: '/admin/merchants', label: '商家审核', icon: 'shield' },
  { to: '/admin/shops', label: '店铺审核', icon: 'store' },
  { to: '/admin/refunds', label: '退款申诉', icon: 'orders' },
  { to: '/admin/accounts', label: '账号治理', icon: 'user' },
  { to: '/admin/coupon-templates', label: '红包模板', icon: 'ticket' },
  { to: '/admin/wallet-rules', label: '钱包规则', icon: 'sliders' },
  { to: '/admin/point-rules', label: '积分规则', icon: 'sliders' },
  { to: '/admin/api-alerts', label: '接口告警', icon: 'eye' },
]
</script>
