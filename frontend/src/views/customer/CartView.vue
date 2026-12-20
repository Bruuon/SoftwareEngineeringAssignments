<template>
  <div class="customer-page">
    <div class="header">
      <div>
        <span class="eyebrow">YOUR BAG</span>
        <h1>我的购物车</h1>
      </div>
      <button type="button" class="action" @click="$router.back()">
        <AppIcon name="arrow-left" :size="15" /> 返回
      </button>
    </div>

    <div v-if="loading" class="state">加载中</div>
    <div v-else-if="errorMessage" class="state error" role="alert">{{ errorMessage }}</div>
    <el-empty v-else-if="groups.length === 0" description="购物车为空">
      <template #image><AppIcon name="bag" :size="30" /></template>
    </el-empty>
    <div v-else class="cart-list">
      <p v-if="actionError" class="error" role="alert">{{ actionError }}</p>
      <section v-for="group in groups" :key="group.shopId" class="panel">
        <div class="section-head">
          <div class="shop-title">
            <AppIcon name="store" :size="20" />
            <h2>{{ group.shopName }}</h2>
            <span v-if="group.orderable" class="pill-tag positive">可下单</span>
            <span v-else class="warn">{{ group.unorderableReason }}</span>
          </div>
          <MomentsHoldButton @confirm="handleClear(group.shopId)">清空</MomentsHoldButton>
        </div>

        <div v-for="item in group.items" :key="item.id" class="cart-item">
          <div class="item-image">
            <img
              v-if="item.itemImage && !failedImages[item.id]"
              :src="normalizeImagePath(item.itemImage)"
              :alt="item.itemName"
              @error="failedImages[item.id] = true"
            />
            <AppIcon v-else name="utensils" :size="26" />
          </div>
          <div class="item-info">
            <h3>{{ item.itemName }}</h3>
            <p v-if="item.dishFlavor" class="meta">{{ item.dishFlavor }}</p>
            <p class="meta">单价 ￥{{ formatMoney(item.unitPrice) }}</p>
            <p v-if="!item.available" class="warn">{{ item.unavailableReason }}</p>
          </div>
          <div class="item-actions">
            <MomentsStepper
              :model-value="item.quantity"
              :min="1"
              :max="100"
              :disabled="pendingItems.has(item.id)"
              :aria-label="`${item.itemName} 数量`"
              compact
              @change="handleQuantityChange(item, $event)"
            />
            <button type="button" class="remove" @click="handleDelete(item.id)">删除</button>
          </div>
          <strong class="line-price numeric">￥{{ formatMoney(item.amount) }}</strong>
        </div>

        <div class="summary">
          <div>
            <h3 class="numeric">总金额 ￥{{ formatMoney(group.totalAmount) }}</h3>
            <p class="meta">
              配送费 ￥{{ formatMoney(group.deliveryFee) }} · 起送价 ￥{{
                formatMoney(group.minOrderAmount)
              }}
            </p>
            <p v-if="shortAmount(group) > 0" class="warn">
              还差 ￥{{ formatMoney(shortAmount(group)) }} 起送
            </p>
          </div>
          <button
            type="button"
            class="action primary"
            :disabled="!group.orderable || shortAmount(group) > 0"
            @click="goCheckout(group)"
          >
            去结算 <AppIcon name="arrow-right" :size="16" />
          </button>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { getCurrentInstance, onMounted, reactive, ref } from 'vue'
import { clearCart, deleteCartItem, getCartItems, updateCartItem } from '../../api/cart'

import AppIcon from '../../components/ui/AppIcon.vue'
import MomentsHoldButton from '../../components/moments/MomentsHoldButton.vue'
import MomentsStepper from '../../components/moments/MomentsStepper.vue'
import './customer.css'

const pendingItems = reactive(new Set())
const failedImages = reactive({})
const actionError = ref('')
const instance = getCurrentInstance()
const loading = ref(false)
const errorMessage = ref('')
const groups = ref([])
let latestRequest = 0

const loadCart = async () => {
  const request = ++latestRequest
  loading.value = groups.value.length === 0
  errorMessage.value = ''
  try {
    const result = await getCartItems()
    if (request === latestRequest) {
      groups.value = result || []
    }
  } catch (error) {
    if (request === latestRequest) {
      errorMessage.value = error?.message || '购物车加载失败'
      groups.value = []
    }
  } finally {
    if (request === latestRequest) {
      loading.value = false
    }
  }
}

const handleQuantityChange = async (item, value) => {
  const quantity = Math.max(1, Number(value) || 1)
  if (pendingItems.has(item.id) || quantity === item.quantity) {
    return
  }
  actionError.value = ''
  pendingItems.add(item.id)
  try {
    await updateCartItem(item.id, quantity)
    await loadCart()
  } catch (error) {
    actionError.value = error?.message || '修改数量失败'
  } finally {
    pendingItems.delete(item.id)
  }
}

const handleDelete = async (id) => {
  actionError.value = ''
  try {
    await deleteCartItem(id)
    await loadCart()
  } catch (error) {
    actionError.value = error?.message || '删除商品失败'
  }
}

const handleClear = async (shopId) => {
  actionError.value = ''
  try {
    await clearCart(shopId)
    await loadCart()
  } catch (error) {
    actionError.value = error?.message || '清空购物车失败'
  }
}

const goCheckout = (group) => {
  if (!group.orderable || shortAmount(group) > 0) {
    return
  }
  instance?.proxy?.$router?.push(`/customer/checkout/${group.shopId}`)
}

const formatMoney = (value) => Number(value || 0).toFixed(2)

const normalizeImagePath = (path) => {
  if (!path) return ''
  return /^(https?:)?\//.test(path) ? path : `/${path}`
}

// 距起送价还差多少，<= 0 表示已达到
const shortAmount = (group) => Number(group.minOrderAmount || 0) - Number(group.totalAmount || 0)

onMounted(loadCart)
</script>

<style scoped>
.cart-list {
  display: grid;
  gap: 20px;
}

.shop-title,
.item-actions,
.summary {
  display: flex;
  align-items: center;
  gap: 10px;
}

.shop-title {
  flex-wrap: wrap;
}

.cart-item {
  display: grid;
  align-items: center;
  grid-template-columns: 72px minmax(0, 1fr) auto 80px;
  gap: 16px;
  padding: 16px 0;
  border-top: 1px solid var(--border-hairline);
}

.item-image {
  position: relative;
  display: grid;
  place-items: center;
  width: 72px;
  height: 72px;
  overflow: hidden;
  border-radius: 14px;
  background: var(--bg-subtle);
  color: var(--ink-muted);
}

.item-image img {
  position: absolute;
  inset: 0;
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.remove {
  padding: 6px;
  border: 0;
  background: transparent;
  color: var(--status-clay);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}

.line-price {
  text-align: right;
}

.summary {
  justify-content: space-between;
  padding-top: 18px;
  border-top: 1px dashed var(--border-strong);
}

.summary .action {
  flex: none;
}

.warn {
  font-size: 13px;
}

@media (max-width: 640px) {
  .cart-item {
    grid-template-columns: 54px minmax(0, 1fr) auto;
    gap: 9px;
  }

  .item-image {
    width: 54px;
    height: 54px;
  }

  .item-actions {
    grid-row: 2;
    grid-column: 2 / -1;
  }

  .line-price {
    grid-row: 1;
    grid-column: 3;
  }
}
</style>
