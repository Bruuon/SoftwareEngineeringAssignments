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
  min-height: 100%;
}
.header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin: 0 0 22px;
}
.header h1 {
  margin: 0;
  font-size: 24px;
}
.header p {
  margin: 8px 0 0;
  color: var(--app-muted);
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
}
.state {
  padding: 34px;
  text-align: center;
  color: var(--app-muted);
  background: #fff;
  border-radius: var(--app-radius);
}
.error {
  color: #f56c6c;
}
.shop-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 18px;
}
.shop-card {
  cursor: pointer;
  transition: transform 0.2s, box-shadow 0.2s;
}
.shop-card:hover {
  transform: translateY(-2px);
}
.shop-cover {
  aspect-ratio: 16 / 9;
  height: auto;
  border-radius: 10px;
  background: linear-gradient(135deg, #fff0bd, #fff8e4);
  color: #d99500;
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
  color: var(--app-text);
}
.status {
  flex-shrink: 0;
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 999px;
}
.open {
  background: #eaf8ef;
  color: #0f9860;
}
.rest {
  background: #f4f4f5;
  color: #909399;
}
.desc {
  min-height: 22px;
  color: var(--app-text);
}
.meta {
  margin: 6px 0;
  color: var(--app-muted);
  font-size: 13px;
}
@media (max-width: 700px) {
  .page {
    min-width: 0;
  }
  .header {
    display: block;
  }
  .actions {
    justify-content: flex-start;
    margin-top: 12px;
  }
  .shop-grid {
    grid-template-columns: 1fr;
  }
}
</style>
