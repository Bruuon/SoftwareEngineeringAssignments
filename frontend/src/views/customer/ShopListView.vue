<template>
  <div class="page">
    <div class="header">
      <div>
        <h1>浏览店铺</h1>
        <p>选择一家正在营业的店铺开始点餐</p>
      </div>
      <div class="actions">
        <el-button @click="$router.push('/customer/cart')">购物车</el-button>
        <el-button @click="$router.push('/customer/address')">地址管理</el-button>
        <el-button @click="$router.push('/customer/orders')">订单列表</el-button>
        <el-button @click="$router.back()">返回</el-button>
      </div>
    </div>

    <div v-if="loading" class="state">加载中</div>
    <div v-else-if="errorMessage" class="state error">{{ errorMessage }}</div>
    <el-empty v-else-if="shops.length === 0" description="暂无店铺" />

    <div v-else class="shop-grid">
      <el-card
        v-for="shop in shops"
        :key="shop.id"
        class="shop-card"
        shadow="hover"
        @click="enterShop(shop)"
      >
        <div class="shop-cover">
          <span v-if="!visibleLogos[shop.id]">店铺</span>
          <img
            v-else
            :src="normalizeImagePath(shop.logo)"
            :alt="shop.shopName || '店铺图片'"
            @error="hideLogo(shop.id)"
          />
        </div>
        <div class="shop-info">
          <div class="shop-title">
            <h2>{{ shop.shopName }}</h2>
            <span :class="['status', shop.businessStatus === 1 ? 'open' : 'rest']">
              {{ shop.businessStatus === 1 ? '营业中' : '休息中' }}
            </span>
          </div>
          <p class="desc">{{ shop.description || shop.address }}</p>
          <p class="meta">{{ shop.address }}</p>
          <p class="meta">{{ shop.phone }}</p>
          <el-button
            type="primary"
            :disabled="shop.businessStatus !== 1"
            @click="enterShop(shop)"
          >
            {{ shop.businessStatus === 1 ? '进入店铺' : '休息中' }}
          </el-button>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { getCurrentInstance, onMounted, ref } from 'vue'
import { getShops } from '../../api/customerShop'

const instance = getCurrentInstance()
const loading = ref(false)
const errorMessage = ref('')
const shops = ref([])
const visibleLogos = ref({})

const loadShops = async () => {
  loading.value = true
  errorMessage.value = ''
  try {
    const page = await getShops({ status: 1, page: 1, pageSize: 10 })
    shops.value = page?.records || []
    visibleLogos.value = Object.fromEntries(
      shops.value.map((shop) => [shop.id, Boolean(shop.logo)]),
    )
  } catch (error) {
    errorMessage.value = error?.message || '店铺加载失败'
    shops.value = []
    visibleLogos.value = {}
  } finally {
    loading.value = false
  }
}

const enterShop = (shop) => {
  if (shop.businessStatus !== 1) return
  instance?.proxy?.$router?.push(`/customer/shops/${shop.id}`)
}

const normalizeImagePath = (path) => {
  if (!path) return ''
  if (/^(https?:)?\/\//.test(path) || path.startsWith('/')) return path
  return `/${path}`
}

const hideLogo = (shopId) => {
  visibleLogos.value = {
    ...visibleLogos.value,
    [shopId]: false,
  }
}

onMounted(loadShops)
</script>

<style scoped>
.page {
  min-height: 100vh;
  background: #f6f7f9;
  padding: 24px;
}
.header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  max-width: 1200px;
  margin: 0 auto 24px;
}
.header h1 {
  margin: 0;
  font-size: 22px;
}
.header p {
  margin: 8px 0 0;
  color: #606266;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
}
.state {
  max-width: 1200px;
  margin: 0 auto;
  padding: 24px;
  text-align: center;
  color: #606266;
}
.error {
  color: #f56c6c;
}
.shop-grid {
  max-width: 1200px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 16px;
}
.shop-card {
  cursor: pointer;
}
.shop-cover {
  height: 120px;
  border-radius: 6px;
  background: linear-gradient(135deg, #e8f3ff, #f5f9ff);
  color: #409eff;
  display: grid;
  place-items: center;
  font-weight: 700;
  overflow: hidden;
}
.shop-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.shop-info {
  padding-top: 12px;
}
.shop-title {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  align-items: center;
}
.shop-title h2 {
  margin: 0;
  font-size: 18px;
}
.status {
  flex-shrink: 0;
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 999px;
}
.open {
  background: #e7f8ef;
  color: #00a870;
}
.rest {
  background: #f4f4f5;
  color: #909399;
}
.desc {
  min-height: 22px;
  color: #303133;
}
.meta {
  margin: 6px 0;
  color: #606266;
  font-size: 13px;
}
@media (max-width: 700px) {
  .header {
    display: block;
  }
  .actions {
    justify-content: flex-start;
    margin-top: 12px;
  }
}
</style>
