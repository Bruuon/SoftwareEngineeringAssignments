<template>
  <div class="page">
    <div class="header">
      <div>
        <h1>店铺点餐</h1>
        <p>选择分类并加入购物车</p>
      </div>
      <div class="actions">
        <el-button @click="router.push('/customer/shops')">返回店铺列表</el-button>
        <el-button type="primary" @click="router.push('/customer/cart')">进入购物车</el-button>
      </div>
    </div>

    <div v-if="loading" class="state">加载中</div>
    <div v-else-if="errorMessage" class="state error">{{ errorMessage }}</div>

    <div v-else class="content">
      <aside class="categories">
        <h2>分类</h2>
        <div v-if="categories.length === 0" class="muted">暂无分类</div>
        <el-button
          v-for="category in categories"
          :key="category.id"
          :type="activeCategoryId === category.id ? 'primary' : 'default'"
          @click="selectCategory(category.id)"
        >
          {{ category.name }}
        </el-button>
      </aside>

      <main class="products">
        <div v-if="products.length === 0" class="state">暂无商品</div>
        <el-card v-for="product in products" :key="product.id" class="product-card">
          <div class="product-image">
            <span v-if="!visibleImages[product.id]">商品</span>
            <img
              v-else
              :src="normalizeImagePath(product.image)"
              :alt="product.name || '商品图片'"
              @error="hideProductImage(product.id)"
            />
          </div>
          <div class="product-info">
            <h2>{{ product.name }}</h2>
            <p class="desc">{{ product.description }}</p>
            <p class="price">￥{{ formatMoney(product.price) }}</p>
            <p class="meta">库存：{{ product.stock }}</p>
            <p class="meta">状态：{{ product.status === 1 ? '上架' : '已下架' }}</p>
            <p v-if="product.stock <= 0" class="warn">已售罄</p>
            <p v-else-if="product.status !== 1" class="warn">已下架</p>
            <el-button
              type="primary"
              :disabled="!canAdd(product)"
              @click="addToCart(product)"
            >
              {{ addButtonText(product) }}
            </el-button>
          </div>
        </el-card>
      </main>
    </div>

    <div v-if="notice" class="notice">{{ notice }}</div>
  </div>
</template>

<script setup>
import { getCurrentInstance, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute } from 'vue-router'
import { addCartItem } from '../../api/cart'
import { getCategories, getProducts } from '../../api/customerShop'

const route = useRoute()
const router = getCurrentInstance()?.proxy?.$router
const shopId = Number(route.params.shopId)

const loading = ref(false)
const errorMessage = ref('')
const notice = ref('')
const categories = ref([])
const products = ref([])
const activeCategoryId = ref(null)
const visibleImages = ref({})

const setProducts = (records) => {
  products.value = records || []
  visibleImages.value = Object.fromEntries(
    products.value.map((product) => [product.id, Boolean(product.image)]),
  )
}

const loadProducts = async (categoryId) => {
  const params = categoryId
    ? { categoryId, page: 1, pageSize: 50 }
    : { page: 1, pageSize: 50 }
  const page = await getProducts(shopId, params)
  setProducts(page?.records || [])
}

const loadPage = async () => {
  loading.value = true
  errorMessage.value = ''
  try {
    const [categoryList] = await Promise.all([
      getCategories(shopId, 1),
      loadProducts(),
    ])
    categories.value = categoryList || []
  } catch (error) {
    errorMessage.value = error?.message || '商品加载失败'
    categories.value = []
    setProducts([])
  } finally {
    loading.value = false
  }
}

const selectCategory = async (categoryId) => {
  activeCategoryId.value = categoryId
  errorMessage.value = ''
  try {
    await loadProducts(categoryId)
  } catch (error) {
    errorMessage.value = error?.message || '商品加载失败'
  }
}

const canAdd = (product) => product.stock > 0 && product.status === 1

const addToCart = async (product) => {
  if (!canAdd(product)) return
  notice.value = ''
  try {
    await addCartItem({
      itemType: 1,
      productId: product.id,
      setmealId: null,
      quantity: 1,
      dishFlavor: null,
    })
    notice.value = `${notice.value} 加入购物车成功`.trim()
    ElMessage.success('加入购物车成功')
  } catch (error) {
    notice.value = error?.message || '加购失败'
    ElMessage.error(notice.value)
  }
}

const formatMoney = (value) => Number(value || 0).toFixed(2)

const addButtonText = (product) => {
  if (product.stock <= 0) return '已售罄'
  if (product.status !== 1) return '已下架'
  return '加入购物车'
}

const normalizeImagePath = (path) => {
  if (!path) return ''
  if (/^(https?:)?\/\//.test(path) || path.startsWith('/')) return path
  return `/${path}`
}

const hideProductImage = (productId) => {
  visibleImages.value = {
    ...visibleImages.value,
    [productId]: false,
  }
}

onMounted(loadPage)
</script>

<style scoped>
.page {
  min-height: 100vh;
  background: #f6f7f9;
  padding: 24px;
}
.header {
  max-width: 1200px;
  margin: 0 auto 24px;
  display: flex;
  justify-content: space-between;
  gap: 16px;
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
  gap: 8px;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: flex-end;
}
.state {
  max-width: 1200px;
  margin: 0 auto;
  padding: 24px;
  text-align: center;
  color: #606266;
}
.error,
.warn {
  color: #f56c6c;
}
.content {
  max-width: 1200px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: 180px 1fr;
  gap: 16px;
}
.categories {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.categories h2 {
  margin: 0 0 8px;
  font-size: 16px;
}
.muted {
  color: #909399;
}
.products {
  display: grid;
  gap: 16px;
}
.product-card :deep(.el-card__body) {
  display: grid;
  grid-template-columns: 120px 1fr;
  gap: 16px;
}
.product-image {
  height: 120px;
  border-radius: 6px;
  background: linear-gradient(135deg, #e8f3ff, #f5f9ff);
  display: grid;
  place-items: center;
  color: #409eff;
  font-weight: 700;
  overflow: hidden;
}
.product-image img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.product-info h2 {
  margin: 0;
  font-size: 18px;
}
.desc,
.meta {
  color: #606266;
}
.price {
  color: #f56c6c;
  font-weight: 700;
}
.notice {
  max-width: 1200px;
  margin: 16px auto 0;
  color: #409eff;
}
@media (max-width: 760px) {
  .header,
  .content {
    display: block;
  }
  .actions {
    justify-content: flex-start;
    margin-top: 12px;
  }
  .categories {
    margin-bottom: 16px;
  }
  .product-card :deep(.el-card__body) {
    grid-template-columns: 1fr;
  }
}
</style>
