<template>
  <div class="customer-home">
    <div class="header">
      <h1>顾客中心</h1>
      <el-button @click="handleLogout">退出登录</el-button>
    </div>

    <div class="cards">
      <el-card class="entry-card" shadow="hover" @click="$router.push('/customer/shops')">
        <div class="icon">🏬</div>
        <h3>浏览店铺</h3>
        <p>查看平台内所有店铺</p>
      </el-card>

      <el-card class="entry-card" shadow="hover" @click="$router.push('/customer/cart')">
        <div class="icon">🛒</div>
        <h3>我的购物车</h3>
        <p>查看已加入的商品</p>
      </el-card>

      <el-card class="entry-card" shadow="hover" @click="$router.push('/customer/orders')">
        <div class="icon">📋</div>
        <h3>我的订单</h3>
        <p>查看订单和支付状态</p>
      </el-card>

      <el-card class="entry-card" shadow="hover" @click="$router.push('/customer/address')">
        <div class="icon">📍</div>
        <h3>收货地址</h3>
        <p>管理我的收货地址</p>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

const router = useRouter()

const handleLogout = () => {
  sessionStorage.removeItem('loginUser')
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<style scoped>
.customer-home {
  min-height: 100vh;
  background: #f6f7f9;
  padding: 24px;
}
.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  max-width: 1200px;
  margin: 0 auto 24px;
}
.header h1 {
  margin: 0;
  font-size: 22px;
}
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 16px;
  max-width: 1200px;
  margin: 0 auto;
}
.entry-card {
  cursor: pointer;
  transition: transform 0.2s;
}
.entry-card:hover {
  transform: translateY(-4px);
}
.icon {
  font-size: 32px;
  margin-bottom: 12px;
}
.entry-card h3 {
  margin: 0 0 8px 0;
  font-size: 16px;
}
.entry-card p {
  margin: 0;
  font-size: 13px;
  color: #909399;
}
</style>