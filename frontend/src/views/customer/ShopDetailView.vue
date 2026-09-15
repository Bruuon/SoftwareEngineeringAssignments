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
        <section v-if="claimable.length > 0" class="coupons">
          <h2>本店可领红包</h2>
          <div class="coupon-row">
            <div v-for="t in claimable" :key="t.id" class="coupon-chip">
              <strong v-if="t.type === 5">免配送费</strong>
              <strong v-else-if="t.type === 3">{{ t.discountRate }} 折</strong>
              <strong v-else>￥{{ fenToYuan(t.faceValue) }}</strong>
              <span class="coupon-name">{{ t.name }}</span>
              <span class="meta">{{ Number(t.threshold) > 0 ? `满 ${fenToYuan(t.threshold)} 可用` : '无门槛' }}</span>
              <el-button size="small" type="danger" :disabled="claiming" @click="claim(t)">领取</el-button>
            </div>
          </div>
          <p v-if="claimNotice" class="meta">{{ claimNotice }}</p>
        </section>

        <section v-if="setmeals.length > 0" class="setmeals">
          <h2>本店套餐</h2>
          <el-card v-for="setmeal in setmeals" :key="setmeal.id" class="product-card">
            <div class="product-image">
              <span v-if="!setmeal.image">套餐</span>
              <img v-else :src="setmeal.image" :alt="setmeal.name" />
            </div>
            <div class="product-info">
              <h2>{{ setmeal.name }}</h2>
              <p class="desc">{{ setmeal.description }}</p>
              <p class="meta">
                包含：<span v-for="(d, i) in setmeal.dishes || []" :key="d.dishId">{{ i > 0 ? '、' : '' }}{{ d.dishName }} ×{{ d.copies }}</span>
              </p>
              <p class="price">￥{{ formatMoney(setmeal.price) }}</p>
              <el-button type="primary" @click="addSetmealToCart(setmeal)">套餐加入购物车</el-button>
            </div>
          </el-card>
        </section>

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
import { getSetmeals } from '../../api/setmeal'
import { claimCoupon, getClaimableTemplates } from '../../api/coupon'
import { fenToYuan, newRequestId } from '../../utils/coupon'

const route = useRoute()
const router = getCurrentInstance()?.proxy?.$router
const shopId = Number(route.params.shopId)

const loading = ref(false)
const errorMessage = ref('')
const notice = ref('')
const categories = ref([])
const products = ref([])
const setmeals = ref([])
const claimable = ref([])
const claiming = ref(false)
const claimNotice = ref('')
const activeCategoryId = ref(null)
const visibleImages = ref({})

const setProducts = (records) => {
  products.value = records || []
  visibleImages.value = Object.fromEntries(
    products.value.map((product) => [product.id, Boolean(product.image)]),
  )
}

// 平台通用 + 本店专属；加载失败不影响点菜
const loadClaimable = async () => {
  try {
    claimable.value = (await getClaimableTemplates(shopId)) || []
  } catch {
    claimable.value = []
  }
}

const claim = async (template) => {
  claimNotice.value = ''
  claiming.value = true
  try {
    await claimCoupon(template.id, newRequestId())
    claimNotice.value = `「${template.name}」领取成功，结算时可选用`
    ElMessage.success('领取成功')
    await loadClaimable()
  } catch (error) {
    claimNotice.value = error?.message || '领取失败'
    ElMessage.error(claimNotice.value)
  } finally {
    claiming.value = false
  }
}

// 套餐加载失败不影响点菜，单独兜底
const loadSetmeals = async () => {
  try {
    const page = await getSetmeals(shopId, { page: 1, pageSize: 50 })
    setmeals.value = page?.records || []
  } catch {
    setmeals.value = []
  }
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
      loadSetmeals(),
      loadClaimable(),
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

// 套餐没有独立库存，能否成单由后端按所含菜品库存判断
const addSetmealToCart = async (setmeal) => {
  notice.value = ''
  try {
    await addCartItem({
      itemType: 2,
      productId: null,
      setmealId: setmeal.id,
      quantity: 1,
      dishFlavor: null,
    })
    notice.value = '加入购物车成功'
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
  min-height: 100%;
}
.header {
  margin: 0 0 22px;
  display: flex;
  justify-content: space-between;
  gap: 16px;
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
  gap: 8px;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: flex-end;
}
.state {
  padding: 34px;
  text-align: center;
  color: var(--app-muted);
  background: #fff;
  border-radius: var(--app-radius);
}
.error,
.warn {
  color: #f56c6c;
}
.content {
  display: grid;
  grid-template-columns: 190px 1fr;
  gap: 18px;
}
.categories {
  display: flex;
  flex-direction: column;
  gap: 8px;
  position: sticky;
  top: 84px;
  align-self: start;
  padding: 14px;
  background: #fff;
  border: 1px solid var(--app-border);
  border-radius: var(--app-radius);
  box-shadow: var(--app-shadow);
}
.categories h2 {
  margin: 0 0 8px;
  font-size: 16px;
}
.muted {
  color: var(--app-muted);
}
.products {
  display: grid;
  gap: 16px;
}
.setmeals {
  display: grid;
  gap: 16px;
}
.coupons h2 {
  margin: 0 0 8px;
  font-size: 16px;
}
.coupon-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.coupon-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  border: 1px dashed #f0a33a;
  border-radius: 10px;
  background: #fff8e8;
  color: #d87800;
}
.coupon-chip .coupon-name {
  color: #303133;
}
.setmeals h2 {
  margin: 0;
  font-size: 16px;
}
.product-card :deep(.el-card__body) {
  display: grid;
  grid-template-columns: 132px 1fr;
  gap: 16px;
}
.product-image {
  aspect-ratio: 1 / 1;
  height: auto;
  border-radius: 10px;
  background: linear-gradient(135deg, #fff0bd, #fff8e4);
  display: grid;
  place-items: center;
  color: #d99500;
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
  color: var(--app-muted);
}
.price {
  color: #e07900;
  font-weight: 800;
  font-size: 18px;
}
.notice {
  margin: 16px auto 0;
  color: #d87800;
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
    position: static;
  }
  .product-card :deep(.el-card__body) {
    grid-template-columns: 1fr;
  }
}
</style>
