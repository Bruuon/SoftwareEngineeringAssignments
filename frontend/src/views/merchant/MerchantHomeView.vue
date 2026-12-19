<template>
  <div class="workspace-page merchant-home">
    <header class="workspace-heading">
      <div>
        <p class="eyebrow">Merchant studio</p>
        <h1>商家工作台</h1>
      </div>
      <el-button @click="handleLogout">退出登录</el-button>
    </header>
    <div class="entries">
      <router-link v-for="entry in entries" :key="entry.path" class="entry-card" :to="entry.path">
        <AppIcon :name="entry.icon" :size="24" />
        <h2>{{ entry.title }}</h2>
        <p>{{ entry.description }}</p>
      </router-link>
    </div>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from '@/components/ui/AppIcon.vue'

const router = useRouter()
const entries = [
  {
    path: '/merchant/analytics',
    icon: 'chart',
    title: '经营看板',
    description: '查看营业额趋势、订单完成率与热销榜',
  },
  {
    path: '/merchant/shops',
    icon: 'store',
    title: '店铺管理',
    description: '创建店铺、修改信息、临时闭店',
  },
  {
    path: '/merchant/categories',
    icon: 'grid',
    title: '分类管理',
    description: '维护菜品分类和套餐分类',
  },
  {
    path: '/merchant/dishes',
    icon: 'utensils',
    title: '商品管理',
    description: '菜品、口味、库存、上下架',
  },
  {
    path: '/merchant/orders',
    icon: 'receipt',
    title: '订单管理',
    description: '查看订单、派送、完成',
  },
]

function handleLogout() {
  sessionStorage.removeItem('loginUser')
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<style src="../../assets/workspace-pages.css"></style>

<style scoped>
.entries {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 230px), 1fr));
  gap: 20px;
}

.entry-card {
  display: block;
  padding: 22px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
  color: var(--ink-primary);
  text-decoration: none;
  transition:
    border-color 180ms var(--ease-out),
    box-shadow 180ms var(--ease-out),
    transform 180ms var(--ease-out);
}

.entry-card:hover {
  border-color: var(--border-strong);
  box-shadow: var(--shadow-float);
  transform: translateY(-2px);
}

.entry-card h2 {
  margin: 18px 0 6px;
  font-size: 18px;
}

.entry-card p {
  margin: 0;
  color: var(--ink-muted);
  font-size: 13px;
}
</style>
