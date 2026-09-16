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
            <div v-for="t in claimable" :key="t.id" class="coupon-chip" :class="{ 'is-claiming': isClaiming(t.id) }">
              <strong v-if="t.type === 5">免配送费</strong>
              <strong v-else-if="t.type === 3">{{ t.discountRate }} 折</strong>
              <strong v-else>￥{{ fenToYuan(t.faceValue) }}</strong>
              <span class="coupon-name">{{ t.name }}</span>
              <span class="meta">{{ Number(t.threshold) > 0 ? `满 ${fenToYuan(t.threshold)} 可用` : '无门槛' }}</span>
              <el-button
                size="small"
                type="danger"
                native-type="button"
                :loading="isClaiming(t.id)"
                :disabled="isClaiming(t.id) || !canClaimTemplate(t)"
                :class="{ 'claim-pressing': isClaiming(t.id) }"
                @click="claim(t, $event)"
              >
                {{ claimButtonText(t) }}
              </el-button>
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
              <el-button
                type="primary"
                native-type="button"
                :loading="isAdding(cartKey('setmeal', setmeal.id))"
                :disabled="isAdding(cartKey('setmeal', setmeal.id))"
                :class="{ 'cart-pressing': isAdding(cartKey('setmeal', setmeal.id)) }"
                @click="addSetmealToCart(setmeal, $event)"
              >
                {{ isAdding(cartKey('setmeal', setmeal.id)) ? '加入中…' : '套餐加入购物车' }}
              </el-button>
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
              native-type="button"
              :loading="isAdding(cartKey('product', product.id))"
              :disabled="!canAdd(product) || isAdding(cartKey('product', product.id))"
              :class="{ 'cart-pressing': isAdding(cartKey('product', product.id)) }"
              @click="addToCart(product, $event)"
            >
              {{ addButtonText(product) }}
            </el-button>
          </div>
        </el-card>
      </main>
    </div>

    <div v-if="notice" class="notice">{{ notice }}</div>
    <button
      ref="cartFabRef"
      type="button"
      class="cart-fab"
      :class="{ 'is-pulsing': cartPulse, 'is-reduced-motion': reduceMotion }"
      aria-label="查看购物车"
      @click="router.push('/customer/cart')"
    >
      <svg viewBox="0 0 24 24" aria-hidden="true">
        <path d="M7 18a2 2 0 1 0 0 4 2 2 0 0 0 0-4Zm10 0a2 2 0 1 0 .01 0H17ZM4.2 4l1.3 9.1A3 3 0 0 0 8.5 16h7.9a3 3 0 0 0 2.9-2.2l1.3-5.1A2 2 0 0 0 18.7 6H7.1L6.8 3.7A2 2 0 0 0 4.8 2H3a1 1 0 0 0 0 2h1.2Zm3.2 4h11.3l-1.2 5.3a1 1 0 0 1-1 .7h-8a1 1 0 0 1-1-.9L7.4 8Z" />
      </svg>
      <span v-if="cartCount > 0" class="cart-badge" :class="{ 'is-bouncing': badgeBounce }">{{ cartCount }}</span>
    </button>
    <Teleport to="body">
      <div v-if="flyingItems.length > 0" class="cart-fly-layer" aria-hidden="true">
        <template v-for="fly in flyingItems" :key="fly.id">
          <img
            v-if="fly.image && !fly.imageFailed"
            class="cart-fly-item cart-fly-image"
            :src="fly.image"
            :style="flyStyle(fly)"
            alt=""
            @error="handleFlyImageError(fly)"
          />
          <span
            v-else
            class="cart-fly-item cart-fly-dot"
            :style="flyStyle(fly)"
          ></span>
        </template>
      </div>
    </Teleport>
    <CouponClaimAnimation ref="claimAnimationRef" />
  </div>
</template>

<script setup>
import { getCurrentInstance, onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute } from 'vue-router'
import { addCartItem, getCartItems } from '../../api/cart'
import { getCategories, getProducts } from '../../api/customerShop'
import { getSetmeals } from '../../api/setmeal'
import { claimCoupon, getClaimableTemplates } from '../../api/coupon'
import { fenToYuan, newRequestId } from '../../utils/coupon'
import CouponClaimAnimation from '../../components/CouponClaimAnimation.vue'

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
const claimingById = reactive({})
const claimNotice = ref('')
const activeCategoryId = ref(null)
const visibleImages = ref({})
const claimAnimationRef = ref(null)
const reduceMotion = ref(false)
const addingByKey = reactive({})
const cartCount = ref(0)
const cartFabRef = ref(null)
const cartPulse = ref(false)
const badgeBounce = ref(false)
const flyingItems = ref([])
const cartAnimationFrames = new Set()
const cartTimers = []
let nextFlyId = 1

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

const claim = async (template, event) => {
  if (isClaiming(template.id) || !canClaimTemplate(template)) return
  claimNotice.value = ''
  claimingById[template.id] = true
  const cardEl = event?.currentTarget?.closest?.('.coupon-chip')
  try {
    await claimCoupon(template.id, newRequestId())
    applyClaimResult(template)
    await playClaimAnimation(template, cardEl)
    claimNotice.value = `「${template.name}」领取成功，结算时可选用`
    ElMessage.success('领取成功，已放入我的红包')
  } catch (error) {
    claimNotice.value = error?.message || '领取失败'
    ElMessage.error(claimNotice.value)
  } finally {
    claimingById[template.id] = false
  }
}

const isClaiming = (id) => Boolean(claimingById[id])
const claimButtonText = (template) => {
  if (isClaiming(template.id)) return '领取中…'
  if (isClaimLimitReached(template)) return '已领取'
  if (template.claimable === false) return template.unavailableReason || '不可领取'
  return '领取'
}

const applyClaimResult = (template) => {
  template.remainingStock = Math.max(0, Number(template.remainingStock || 0) - 1)
  template.claimedCount = Number(template.claimedCount || 0) + 1
  template.claimable = template.claimedCount < claimLimit(template)
  template.unavailableReason = template.claimable ? null : '已达领取上限'
}

const canClaimTemplate = (template) => template.claimable !== false && !isClaimLimitReached(template)
const isClaimLimitReached = (template) => Number(template.claimedCount || 0) >= claimLimit(template)
const claimLimit = (template) => Number(template.claimLimit ?? template.perUserLimit ?? 1)

const playClaimAnimation = async (template, cardEl) => {
  await claimAnimationRef.value?.play({
    fromRect: cardEl?.getBoundingClientRect?.() || fallbackClaimRect(),
    toRect: findCouponNavRect(),
    coupon: claimAnimationCoupon(template),
    reduceMotion: reduceMotion.value,
  })
  pulseCouponNav()
}

const claimAnimationCoupon = (template) => ({
  name: template.name || '',
  valueText: template.type === 5
    ? '免配送费'
    : template.type === 3
      ? `${template.discountRate} 折`
      : `￥${fenToYuan(template.faceValue)}`,
  thresholdText: Number(template.threshold) > 0 ? `满 ${fenToYuan(template.threshold)} 可用` : '无门槛',
  typeText: ({ 1: '无门槛券', 2: '满减券', 3: '折扣券', 4: '品类券', 5: '免配送费券' }[template.type] || '红包'),
})

const fallbackClaimRect = () => ({
  left: window.innerWidth / 2 - 120,
  top: window.innerHeight / 2 - 40,
  width: 240,
  height: 80,
})

const findCouponNavRect = () => {
  const target = document.querySelector('a[href="/customer/coupons"]')
  const rect = target?.getBoundingClientRect?.()
  if (!rect || rect.bottom < 0 || rect.top > window.innerHeight || rect.right < 0 || rect.left > window.innerWidth) {
    return null
  }
  return rect
}

const pulseCouponNav = () => {
  const target = document.querySelector('a[href="/customer/coupons"]')
  if (!target?.animate) return
  target.animate(
    [
      { transform: 'scale(1)' },
      { transform: 'scale(1.08)' },
      { transform: 'scale(1)' },
    ],
    { duration: reduceMotion.value ? 1 : 360, easing: 'ease-out' },
  )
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
      refreshCartCount(),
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

const cartKey = (type, id) => `${type}:${id}`
const isAdding = (key) => Boolean(addingByKey[key])

const addToCart = async (product, event) => {
  if (!canAdd(product)) return
  const key = cartKey('product', product.id)
  if (isAdding(key)) return
  notice.value = ''
  addingByKey[key] = true
  const flyStart = captureCartFlyStart(event?.currentTarget)
  try {
    await addCartItem({
      itemType: 1,
      productId: product.id,
      setmealId: null,
      quantity: 1,
      dishFlavor: null,
    })
    await handleCartAddSuccess(flyStart)
  } catch (error) {
    notice.value = error?.message || '加购失败'
    ElMessage.error(notice.value)
  } finally {
    addingByKey[key] = false
  }
}

// 套餐没有独立库存，能否成单由后端按所含菜品库存判断
const addSetmealToCart = async (setmeal, event) => {
  const key = cartKey('setmeal', setmeal.id)
  if (isAdding(key)) return
  notice.value = ''
  addingByKey[key] = true
  const flyStart = captureCartFlyStart(event?.currentTarget)
  try {
    await addCartItem({
      itemType: 2,
      productId: null,
      setmealId: setmeal.id,
      quantity: 1,
      dishFlavor: null,
    })
    await handleCartAddSuccess(flyStart)
  } catch (error) {
    notice.value = error?.message || '加购失败'
    ElMessage.error(notice.value)
  } finally {
    addingByKey[key] = false
  }
}

const handleCartAddSuccess = async (flyStart) => {
  if (!reduceMotion.value) {
    await playCartFly(flyStart)
  }
  await refreshCartCount()
  pulseCartFab()
  notice.value = '加入购物车成功'
  ElMessage.success('已加入购物车')
}

const refreshCartCount = async () => {
  try {
    cartCount.value = countCartItems((await getCartItems()) || [])
  } catch {
    cartCount.value = 0
  }
}

const countCartItems = (groups) =>
  groups.reduce((total, group) => {
    const items = Array.isArray(group?.items) ? group.items : []
    return total + items.reduce((sum, item) => sum + Number(item?.quantity || 0), 0)
  }, 0)

const playCartFly = (start) =>
  new Promise((resolve) => {
    const targetRect = cartFabRef.value?.getBoundingClientRect?.()
    const p0 = normalizeFlyPoint(start)
    const p2 = normalizeFlyPoint(rectToCenter(targetRect))
    if (!p0 || !p2) {
      resolve()
      return
    }

    const p1 = {
      x: (p0.x + p2.x) / 2,
      y: Math.min(p0.y, p2.y) - Math.min(160, Math.max(80, Math.abs(p0.x - p2.x) * 0.18)),
    }
    const fly = {
      id: nextFlyId++,
      image: start.image || '',
      imageFailed: false,
      size: start.size,
      x: p0.x,
      y: p0.y,
      scale: 1,
      opacity: 1,
      rotation: 0,
    }
    flyingItems.value = [...flyingItems.value, fly]
    const duration = 780
    const startedAt = performance.now()

    const step = (now) => {
      const raw = Math.min(1, (now - startedAt) / duration)
      const t = 1 - Math.pow(1 - raw, 3)
      const x = quadraticBezier(p0.x, p1.x, p2.x, t)
      const y = quadraticBezier(p0.y, p1.y, p2.y, t)
      const scale = 1 - 0.75 * t
      const opacity = raw > 0.8 ? 1 - ((raw - 0.8) / 0.2) * 0.6 : 1
      const rotate = 15 * t
      updateFlyingItem(fly.id, { x, y, scale, opacity, rotation: rotate })
      if (raw < 1) {
        const frame = requestAnimationFrame(step)
        cartAnimationFrames.add(frame)
      } else {
        removeFlyingItem(fly.id)
        resolve()
      }
    }

    const warmup = window.setTimeout(() => {
      const frame = requestAnimationFrame(step)
      cartAnimationFrames.add(frame)
    }, 120)
    cartTimers.push(warmup)
  })

const captureCartFlyStart = (buttonEl) => {
  const card = buttonEl?.closest?.('.product-card')
  const image = card?.querySelector?.('.product-image img')
  const imageRect = validRect(image?.getBoundingClientRect?.())
  const buttonRect = validRect(buttonEl?.getBoundingClientRect?.())
  const sourceRect = imageRect || buttonRect || fallbackCartStartRect()
  return {
    x: sourceRect.left + sourceRect.width / 2,
    y: sourceRect.top + sourceRect.height / 2,
    size: imageRect ? 52 : 22,
    image: imageRect ? (image?.currentSrc || image?.src || '') : '',
  }
}

const validRect = (rect) => {
  if (!rect || !Number.isFinite(rect.left) || !Number.isFinite(rect.top) || rect.width <= 0 || rect.height <= 0) {
    return null
  }
  return rect
}

const fallbackCartStartRect = () => ({
  left: window.innerWidth / 2 - 11,
  top: window.innerHeight / 2 - 11,
  width: 22,
  height: 22,
})

const rectToCenter = (rect) => {
  const valid = validRect(rect)
  if (!valid) return null
  return {
    x: valid.left + valid.width / 2,
    y: valid.top + valid.height / 2,
  }
}

const normalizeFlyPoint = (point) => {
  if (!point || !Number.isFinite(point.x) || !Number.isFinite(point.y)) return null
  return point
}

const flyStyle = (fly) => ({
  width: `${fly.size}px`,
  height: `${fly.size}px`,
  opacity: fly.opacity,
  transform: `translate3d(${fly.x - fly.size / 2}px, ${fly.y - fly.size / 2}px, 0) scale(${fly.scale}) rotate(${fly.rotation}deg)`,
})

const handleFlyImageError = (fly) => {
  updateFlyingItem(fly.id, { imageFailed: true, size: 22 })
}

const updateFlyingItem = (id, patch) => {
  flyingItems.value = flyingItems.value.map((item) => (
    item.id === id ? { ...item, ...patch } : item
  ))
}

const quadraticBezier = (p0, p1, p2, t) => {
  const u = 1 - t
  return u * u * p0 + 2 * u * t * p1 + t * t * p2
}

const pulseCartFab = () => {
  cartPulse.value = true
  badgeBounce.value = true
  cartTimers.push(window.setTimeout(() => {
    cartPulse.value = false
    badgeBounce.value = false
  }, reduceMotion.value ? 180 : 360))
}

const removeFlyingItem = (id) => {
  flyingItems.value = flyingItems.value.filter((item) => item.id !== id)
}

const cleanupCartAnimations = () => {
  cartAnimationFrames.forEach((frame) => cancelAnimationFrame(frame))
  cartAnimationFrames.clear()
  while (cartTimers.length) window.clearTimeout(cartTimers.pop())
  flyingItems.value = []
}

const formatMoney = (value) => Number(value || 0).toFixed(2)

const addButtonText = (product) => {
  if (product.stock <= 0) return '已售罄'
  if (product.status !== 1) return '已下架'
  if (isAdding(cartKey('product', product.id))) return '加入中…'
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

onMounted(() => {
  reduceMotion.value = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches || false
  loadPage()
})

onUnmounted(() => {
  cleanupCartAnimations()
})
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
.coupon-chip.is-claiming {
  box-shadow: 0 0 0 3px rgba(255, 201, 40, 0.18);
}
.claim-pressing {
  animation: claim-press 120ms ease-out 1;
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
.cart-fab {
  position: fixed;
  right: 24px;
  bottom: calc(24px + env(safe-area-inset-bottom));
  z-index: 1200;
  width: 56px;
  height: 56px;
  display: grid;
  place-items: center;
  border: 0;
  border-radius: 50%;
  color: #2b2f3a;
  background: #ffc928;
  box-shadow: 0 12px 28px rgba(209, 127, 0, 0.32);
  cursor: pointer;
  transition: transform 0.18s ease, background-color 0.18s ease, box-shadow 0.18s ease;
}
.cart-fab:hover {
  transform: translateY(-2px);
  background: #ffd957;
  box-shadow: 0 14px 32px rgba(209, 127, 0, 0.38);
}
.cart-fab svg {
  width: 28px;
  height: 28px;
  fill: currentColor;
}
.cart-fab.is-pulsing {
  animation: cart-pop 350ms ease-out 1;
}
.cart-fab.is-reduced-motion.is-pulsing {
  animation: cart-color 180ms ease-out 1;
}
.cart-badge {
  position: absolute;
  top: -5px;
  right: -5px;
  min-width: 22px;
  height: 22px;
  padding: 0 6px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 999px;
  color: #fff;
  background: #ff4d3f;
  font-size: 12px;
  font-weight: 800;
  line-height: 1;
  box-shadow: 0 4px 10px rgba(255, 77, 63, 0.35);
}
.cart-badge.is-bouncing {
  animation: badge-bounce 350ms ease-out 1;
}
.cart-fly-layer {
  position: fixed;
  inset: 0;
  z-index: 10000;
  overflow: visible;
  pointer-events: none;
}
.cart-fly-item {
  position: fixed;
  left: 0;
  top: 0;
  display: block;
  pointer-events: none;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.2);
  will-change: transform, opacity;
}
.cart-fly-image {
  object-fit: cover;
  border-radius: 12px;
  background: #fff8e8;
}
.cart-fly-dot {
  border-radius: 50%;
  background: linear-gradient(135deg, #ffcf33, #ff8a00);
  box-shadow: 0 4px 14px rgba(255, 153, 0, 0.5);
}
@keyframes claim-press {
  0% { transform: scale(1); }
  55% { transform: scale(0.94); }
  100% { transform: scale(1); }
}
@keyframes cart-pop {
  0% { transform: scale(1); }
  45% { transform: scale(1.18); }
  72% { transform: scale(0.94); }
  100% { transform: scale(1); }
}
@keyframes cart-color {
  0%, 100% { background: #ffc928; }
  50% { background: #ffdd67; }
}
@keyframes badge-bounce {
  0% { transform: scale(1); }
  50% { transform: scale(1.24); }
  100% { transform: scale(1); }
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
  .cart-fab {
    right: 18px;
    bottom: calc(20px + env(safe-area-inset-bottom));
    width: 54px;
    height: 54px;
  }
}
@media (prefers-reduced-motion: reduce) {
  .claim-pressing,
  .cart-fab,
  .cart-fab.is-pulsing,
  .cart-badge.is-bouncing {
    animation: none;
    transition: none;
  }
}
</style>
