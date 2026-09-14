<template>
  <div class="merchant-home">
    <div class="header">
      <h1>商家工作台</h1>
      <el-button @click="handleLogout">退出登录</el-button>
    </div>

    <div class="cards">
      <el-card class="entry-card" shadow="hover" @click="$router.push('/merchant/shops')">
        <div class="icon">🏪</div>
        <h3>店铺管理</h3>
        <p>创建店铺、修改信息、临时闭店</p>
      </el-card>

      <el-card class="entry-card" shadow="hover" @click="$router.push('/merchant/categories')">
        <div class="icon">📂</div>
        <h3>分类管理</h3>
        <p>维护菜品分类和套餐分类</p>
      </el-card>

      <el-card class="entry-card" shadow="hover" @click="$router.push('/merchant/dishes')">
        <div class="icon">🍽️</div>
        <h3>商品管理</h3>
        <p>菜品、口味、库存、上下架</p>
      </el-card>

      <el-card class="entry-card" shadow="hover" @click="$router.push('/merchant/orders')">
        <div class="icon">📋</div>
        <h3>订单管理</h3>
        <p>查看订单、派送、完成</p>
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
.merchant-home {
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