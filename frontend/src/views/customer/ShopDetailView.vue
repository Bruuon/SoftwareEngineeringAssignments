<template>
  <div class="customer-page menu">
    <div class="header shop-header">
      <div>
        <span class="eyebrow">SHOP MENU</span>
        <h1>{{ shop?.shopName || '店铺点餐' }}</h1>
        <p v-if="shop" class="meta numeric">
          起送 ￥{{ formatMoney(shop.minOrderAmount) }} · 配送 ￥{{ formatMoney(shop.deliveryFee) }}
          <template v-if="shop.address"> · {{ shop.address }}</template>
          <template v-if="shop.phone">
            · <a :href="'tel:' + shop.phone">{{ shop.phone }}</a>
          </template>
        </p>
        <p v-if="shopUnavailable" class="meta warn">{{ shopUnavailable }}</p>
      </div>
      <div class="header-actions">
        <button type="button" class="action" @click="router.push('/customer/shops')">
          <AppIcon name="arrow-left" :size="15" /> 返回店铺列表
        </button>
        <button type="button" class="action dark" @click="router.push('/customer/cart')">
          <AppIcon name="bag" :size="15" /> 进入购物车
        </button>
      </div>
    </div>

    <div v-if="loading" class="state">加载中</div>
    <div v-else-if="errorMessage" class="state error">{{ errorMessage }}</div>
    <div v-else class="menu-content">
      <section v-if="claimable.length" class="coupons">
        <h2>本店可领红包</h2>
        <div class="coupon-row">
          <article v-for="t in claimable" :key="t.id" class="coupon-chip">
            <strong class="numeric">{{ claimAnimationCoupon(t).valueText }}</strong>
            <div>
              <h3>{{ t.name }}</h3>
              <p class="meta">{{ claimAnimationCoupon(t).thresholdText }}</p>
            </div>
            <button
              type="button"
              class="action dark"
              :disabled="isClaiming(t.id) || !canClaimTemplate(t)"
              @click="claim(t, $event)"
            >
              {{ claimButtonText(t) }}
            </button>
          </article>
        </div>
        <p v-if="claimNotice" class="meta" role="status">{{ claimNotice }}</p>
      </section>

      <div class="menu-head">
        <h2>点餐菜单</h2>
        <MomentsLeafTabs
          :model-value="activeCategoryId"
          :options="categoryOptions"
          aria-label="商品与套餐分类"
          @change="selectCategory"
        />
      </div>
      <template v-if="activeCategoryId !== 'setmeal'">
        <p v-if="productsLoading" class="state" role="status">正在加载商品</p>
        <div v-else-if="productError" class="state error" role="alert">
          <p>{{ productError }}</p>
          <button type="button" class="action" @click="loadProducts(activeCategoryId)">重试</button>
        </div>
        <p v-else-if="!products.length" class="state">暂无商品</p>
        <div v-else class="food-grid">
          <MenuCard
            v-for="product in products"
            :key="product.id"
            :item="product"
            :label="addButtonText(product)"
            :loading="isAdding(cartKey('product', product.id))"
            :disabled="!canAdd(product)"
            @add="addToCart(product, $event)"
          />
        </div>
      </template>
      <section v-if="showSetmeals">
        <h2>本店套餐</h2>
        <div class="food-grid">
          <MenuCard
            v-for="setmeal in setmeals"
            :key="setmeal.id"
            :item="setmeal"
            setmeal
            :label="setmealButtonText(setmeal)"
            :loading="isAdding(cartKey('setmeal', setmeal.id))"
            :disabled="Boolean(shopUnavailable)"
            @add="addSetmealToCart(setmeal, $event)"
          />
        </div>
      </section>
    </div>

    <p v-if="notice" class="notice" role="status">{{ notice }}</p>
    <button
      ref="cartFabRef"
      type="button"
      class="cart-fab"
      :class="{ 'is-pulsing': cartPulse }"
      :aria-label="cartLabel"
      @click="router.push('/customer/cart')"
    >
      <AppIcon name="bag" :size="22" />
      <span>购物袋</span>
      <template v-if="cartCount > 0">
        <span class="cart-badge numeric">{{ cartCount }}</span>
        <span class="cart-badge numeric">￥{{ cartAmount }}</span>
        <span v-if="belowMinimum" class="cart-badge cart-warning">未达起送价</span>
      </template>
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
          <span v-else class="cart-fly-item cart-fly-dot" :style="flyStyle(fly)"></span>
        </template>
      </div>
    </Teleport>
    <CouponClaimAnimation ref="claimAnimationRef" />
  </div>
</template>

<script setup>
import { computed, getCurrentInstance, onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute } from 'vue-router'
import { addCartItem, getCartItems } from '../../api/cart'
import { getCategories, getProducts, getShopDetail } from '../../api/customerShop'
import { getSetmeals } from '../../api/setmeal'
import { claimCoupon, getClaimableTemplates } from '../../api/coupon'
import { fenToYuan, newRequestId } from '../../utils/coupon'
import CouponClaimAnimation from '../../components/CouponClaimAnimation.vue'

import AppIcon from '../../components/ui/AppIcon.vue'
import MomentsLeafTabs from '../../components/moments/MomentsLeafTabs.vue'
import MenuCard from './MenuCard.vue'
import './customer.css'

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
const activeCategoryId = ref('all')
const shop = ref(null)
const shopUnavailable = computed(
  () => ['店铺休息中', '', '店铺临时闭店', '店铺已关店'][shop.value?.businessStatus] ?? '',
)
const categoryOptions = computed(() => {
  const options = [
    { value: 'all', label: '全部' },
    ...categories.value.map((category) => ({ value: category.id, label: category.name })),
  ]
  if (setmeals.value.length) {
    options.push({ value: 'setmeal', label: '套餐' })
  }
  return options
})
const showSetmeals = computed(
  () => setmeals.value.length > 0 && ['all', 'setmeal'].includes(activeCategoryId.value),
)
const claimAnimationRef = ref(null)
const reduceMotion = ref(false)
const addingByKey = reactive({})
const shopCart = ref(null)
const cartCount = computed(() =>
  (shopCart.value?.items ?? []).reduce((sum, item) => sum + Number(item.quantity), 0),
)
const cartTotal = computed(() => Number(shopCart.value?.totalAmount ?? 0))
const cartAmount = computed(() => formatMoney(cartTotal.value).replace(/\.00$/, ''))
const belowMinimum = computed(() =>
  cartTotal.value < Number(shopCart.value?.minOrderAmount ?? shop.value?.minOrderAmount ?? 0),
)
const cartLabel = computed(() => {
  if (!cartCount.value) return '查看购物车'
  return `查看购物车，本店共${cartCount.value}件，￥${cartAmount.value}${belowMinimum.value ? '，未达起送价' : ''}`
})
const cartFabRef = ref(null)
const cartPulse = ref(false)
const flyingItems = ref([])
const cartAnimationFrames = new Set()
const cartTimers = []
let nextFlyId = 1

// 平台通用 + 本店专属；加载失败不影响点菜
const loadClaimable = async () => {
  try {
    claimable.value = (await getClaimableTemplates(shopId)) || []
  } catch {
    claimable.value = []
  }
}

const claim = async (template, event) => {
  if (isClaiming(template.id) || !canClaimTemplate(template)) {
    return
  }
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
  if (isClaiming(template.id)) {
    return '领取中…'
  }
  if (isClaimLimitReached(template)) {
    return '已领取'
  }
  if (template.claimable === false) {
    return template.unavailableReason || '不可领取'
  }
  return '领取'
}

const applyClaimResult = (template) => {
  template.remainingStock = Math.max(0, Number(template.remainingStock || 0) - 1)
  template.claimedCount = Number(template.claimedCount || 0) + 1
  template.claimable = template.claimedCount < claimLimit(template)
  template.unavailableReason = template.claimable ? null : '已达领取上限'
}

const canClaimTemplate = (template) =>
  template.claimable !== false && !isClaimLimitReached(template)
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
  valueText:
    template.type === 5
      ? '免配送费'
      : template.type === 3
        ? `${template.discountRate} 折`
        : `￥${fenToYuan(template.faceValue)}`,
  thresholdText:
    Number(template.threshold) > 0 ? `满 ${fenToYuan(template.threshold)} 可用` : '无门槛',
  typeText:
    { 1: '无门槛券', 2: '满减券', 3: '折扣券', 4: '品类券', 5: '免配送费券' }[template.type] ||
    '红包',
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
  if (
    !rect ||
    rect.bottom < 0 ||
    rect.top > window.innerHeight ||
    rect.right < 0 ||
    rect.left > window.innerWidth
  ) {
    return null
  }
  return rect
}

const pulseCouponNav = () => {
  const target = document.querySelector('a[href="/customer/coupons"]')
  if (!target?.animate) {
    return
  }
  target.animate(
    [{ transform: 'scale(1)' }, { transform: 'scale(1.08)' }, { transform: 'scale(1)' }],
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

const productsLoading = ref(false)
const productError = ref('')
let productRequest = 0

const loadShop = async () => {
  try {
    shop.value = await getShopDetail(shopId)
  } catch {
    shop.value = null
  }
}

const loadProducts = async (categoryId = 'all') => {
  const request = ++productRequest
  const params = { page: 1, pageSize: 50 }
  if (categoryId !== 'all') {
    params.categoryId = categoryId
  }

  productsLoading.value = true
  productError.value = ''
  try {
    const page = await getProducts(shopId, params)
    if (request === productRequest) {
      products.value = page?.records || []
    }
  } catch (error) {
    if (request === productRequest) {
      productError.value = error?.message || '商品加载失败'
      products.value = []
    }
  } finally {
    if (request === productRequest) {
      productsLoading.value = false
    }
  }
}

const loadPage = async () => {
  loading.value = true
  errorMessage.value = ''
  try {
    const [categoryList] = await Promise.all([
      getCategories(shopId, 1),
      loadProducts(),
      loadSetmeals(),
      loadShop(),
      loadClaimable(),
      refreshShopCart(),
    ])
    categories.value = categoryList || []
  } catch (error) {
    errorMessage.value = error?.message || '商品加载失败'
    categories.value = []
    products.value = []
  } finally {
    loading.value = false
  }
}

const selectCategory = (categoryId) => {
  activeCategoryId.value = categoryId
  if (categoryId === 'setmeal') {
    productRequest += 1
    productError.value = ''
    productsLoading.value = false
    return
  }
  return loadProducts(categoryId)
}

const canAdd = (product) => !shopUnavailable.value && product.stock > 0 && product.status === 1

const cartKey = (type, id) => `${type}:${id}`
const isAdding = (key) => Boolean(addingByKey[key])

const addToCart = async (product, event) => {
  if (!canAdd(product)) {
    return
  }
  const key = cartKey('product', product.id)
  if (isAdding(key)) {
    return
  }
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
  if (shopUnavailable.value || isAdding(key)) {
    return
  }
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
  await refreshShopCart()
  pulseCartFab()
  notice.value = '加入购物车成功'
  ElMessage.success('已加入购物车')
}

let cartRequest = 0
const refreshShopCart = async () => {
  const request = ++cartRequest
  try {
    const groups = await getCartItems()
    if (request === cartRequest) {
      shopCart.value = groups?.find((group) => Number(group.shopId) === shopId) ?? null
    }
  } catch {
    if (request === cartRequest) shopCart.value = null
  }
}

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
    image: imageRect ? image?.currentSrc || image?.src || '' : '',
  }
}

const validRect = (rect) => {
  if (
    !rect ||
    !Number.isFinite(rect.left) ||
    !Number.isFinite(rect.top) ||
    rect.width <= 0 ||
    rect.height <= 0
  ) {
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
  if (!valid) {
    return null
  }
  return {
    x: valid.left + valid.width / 2,
    y: valid.top + valid.height / 2,
  }
}

const normalizeFlyPoint = (point) => {
  if (!point || !Number.isFinite(point.x) || !Number.isFinite(point.y)) {
    return null
  }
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
  flyingItems.value = flyingItems.value.map((item) =>
    item.id === id ? { ...item, ...patch } : item,
  )
}

const quadraticBezier = (p0, p1, p2, t) => {
  const u = 1 - t
  return u * u * p0 + 2 * u * t * p1 + t * t * p2
}

const pulseCartFab = () => {
  cartPulse.value = true
  cartTimers.push(
    window.setTimeout(
      () => {
        cartPulse.value = false
      },
      reduceMotion.value ? 180 : 360,
    ),
  )
}

const removeFlyingItem = (id) => {
  flyingItems.value = flyingItems.value.filter((item) => item.id !== id)
}

const cleanupCartAnimations = () => {
  cartAnimationFrames.forEach((frame) => cancelAnimationFrame(frame))
  cartAnimationFrames.clear()
  while (cartTimers.length) {
    window.clearTimeout(cartTimers.pop())
  }
  flyingItems.value = []
}

const formatMoney = (value) => Number(value || 0).toFixed(2)

const addButtonText = (product) => {
  if (shopUnavailable.value) {
    return shopUnavailable.value
  }
  if (product.stock <= 0) {
    return '已售罄'
  }
  if (product.status !== 1) {
    return '已下架'
  }
  if (isAdding(cartKey('product', product.id))) {
    return '加入中…'
  }
  return '加入购物车'
}

const setmealButtonText = (setmeal) =>
  shopUnavailable.value || (isAdding(cartKey('setmeal', setmeal.id)) ? '加入中…' : '套餐加入购物车')

onMounted(() => {
  reduceMotion.value = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches || false
  loadPage()
})

onUnmounted(() => {
  cleanupCartAnimations()
})
</script>

<style scoped>
.shop-header {
  padding: 24px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-subtle);
}

.shop-header .meta {
  margin-top: 8px;
}

.header-actions,
.coupon-chip,
.menu-head {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-actions,
.menu-head {
  flex-wrap: wrap;
}

.menu-head {
  justify-content: space-between;
}

.menu-content {
  display: grid;
  gap: 18px;
}

.coupons h2,
.menu-content section > h2 {
  margin-bottom: 12px;
}

.coupon-row,
.food-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(320px, 100%), 1fr));
  gap: 16px;
}

.coupon-chip {
  padding: 14px;
  border: 1px dashed rgba(234, 88, 43, 0.35);
  border-radius: 14px;
  background: #FFF9F0;
}

.coupon-chip > strong {
  flex: none;
  color: var(--accent-terracotta);
  font-size: 20px;
}

.coupon-chip h3 {
  font-size: 14px;
}

.coupon-chip .action {
  flex: none;
  min-height: 32px;
  margin-left: auto;
  padding: 5px 12px;
}

.notice {
  margin-top: 16px;
  color: var(--ink-secondary);
}

.cart-fab {
  position: fixed;
  /* 右侧为点餐助手留出位置 */
  right: max(180px, calc((100vw - 1110px) / 2));
  bottom: calc(28px + env(safe-area-inset-bottom));
  z-index: 8;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  flex-wrap: wrap;
  max-width: calc(100vw - 32px);
  min-height: 48px;
  padding: 8px 14px;
  white-space: nowrap;
  border: 0;
  border-radius: var(--radius-pill);
  color: var(--on-espresso);
  background: var(--bg-espresso);
  box-shadow: var(--shadow-float);
  font: inherit;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
}

.cart-fab.is-pulsing {
  animation: cart-pop 350ms var(--spring);
}

.cart-badge {
  min-width: 24px;
  padding: 0 8px;
  line-height: 24px;
  text-align: center;
  border-radius: var(--radius-pill);
  color: var(--on-amber);
  background: var(--accent-amber);
}

.cart-warning {
  color: #000;
  background: #ff5252;
  font-size: 13px;
}

.cart-fly-layer {
  position: fixed;
  inset: 0;
  z-index: 10000;
  pointer-events: none;
}

.cart-fly-item {
  position: fixed;
  top: 0;
  left: 0;
  display: block;
  border-radius: 14px;
  object-fit: cover;
  box-shadow: var(--shadow-float);
  will-change: transform, opacity;
}

.cart-fly-dot {
  border-radius: 50%;
  background: var(--accent-amber);
}

@keyframes cart-pop {
  40% {
    transform: scale(1.08);
  }
}

@media (max-width: 1000px) {
  .cart-fab {
    right: auto;
    left: 16px;
    bottom: calc(88px + env(safe-area-inset-bottom));
  }

  .menu {
    padding-bottom: 56px;
  }
}

@media (max-width: 520px) {
  .cart-fab {
    gap: 5px;
    padding-inline: 10px;
  }

  .menu {
    padding-bottom: 116px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .cart-fab.is-pulsing {
    animation: none;
  }
}
</style>
