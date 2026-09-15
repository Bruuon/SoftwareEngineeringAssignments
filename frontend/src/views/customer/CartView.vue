<template>
  <div class="page">
    <div class="header">
      <div>
        <h1>我的购物车</h1>
        <p>按店铺管理已选商品</p>
      </div>
      <el-button @click="$router.back()">返回</el-button>
    </div>

    <div v-if="loading" class="state">加载中</div>
    <div v-else-if="errorMessage" class="state error">{{ errorMessage }}</div>
    <el-empty v-else-if="groups.length === 0" description="购物车为空" />

    <div v-else class="cart-list">
      <el-card v-for="group in groups" :key="group.shopId" class="shop-cart">
        <div class="shop-head">
          <div>
            <h2>{{ group.shopName }}</h2>
            <p v-if="!group.orderable" class="warn">{{ group.unorderableReason }}</p>
            <p v-else class="ok">可下单</p>
          </div>
          <el-button @click="handleClear(group.shopId)">清空</el-button>
        </div>

        <div v-for="item in group.items" :key="item.id" class="cart-item">
          <div class="item-image">
            <span v-if="!item.itemImage">商品</span>
            <img v-else :src="item.itemImage" :alt="item.itemName" />
          </div>
          <div class="item-info">
            <h3>{{ item.itemName }}</h3>
            <p v-if="item.dishFlavor" class="meta">{{ item.dishFlavor }}</p>
            <p class="meta">单价：￥{{ formatMoney(item.unitPrice) }}</p>
            <p class="meta">小计：￥{{ formatMoney(item.amount) }}</p>
            <p v-if="!item.available" class="warn">{{ item.unavailableReason }}</p>
          </div>
          <div class="item-actions">
            <el-input-number
              :model-value="item.quantity"
              :min="1"
              @change="(value) => handleQuantityChange(item, value)"
            />
            <span class="quantity">数量：{{ item.quantity }}</span>
            <el-button @click="handleDelete(item.id)">删除</el-button>
          </div>
        </div>

        <div class="summary">
          <div class="summary-amount">
            <span>总金额：￥{{ formatMoney(group.totalAmount) }}</span>
            <span class="meta">配送费：￥{{ formatMoney(group.deliveryFee) }}　起送价：￥{{ formatMoney(group.minOrderAmount) }}</span>
            <span v-if="shortAmount(group) > 0" class="warn">还差 ￥{{ formatMoney(shortAmount(group)) }} 起送</span>
          </div>
          <el-button
            type="primary"
            :disabled="!group.orderable || shortAmount(group) > 0"
            @click="goCheckout(group)"
          >
            去结算
          </el-button>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { getCurrentInstance, onMounted, ref } from 'vue'
import {
  clearCart,
  deleteCartItem,
  getCartItems,
  updateCartItem,
} from '../../api/cart'

const instance = getCurrentInstance()
const loading = ref(false)
const errorMessage = ref('')
const groups = ref([])

const loadCart = async () => {
  loading.value = true
  errorMessage.value = ''
  try {
    groups.value = await getCartItems() || []
  } catch (error) {
    errorMessage.value = error?.message || '购物车加载失败'
    groups.value = []
  } finally {
    loading.value = false
  }
}

const handleQuantityChange = async (item, value) => {
  const quantity = Math.max(1, Number(value) || 1)
  await updateCartItem(item.id, quantity)
  await loadCart()
}

const handleDelete = async (id) => {
  await deleteCartItem(id)
  await loadCart()
}

const handleClear = async (shopId) => {
  await clearCart(shopId)
  await loadCart()
}

const goCheckout = (group) => {
  if (!group.orderable || shortAmount(group) > 0) return
  instance?.proxy?.$router?.push(`/customer/checkout/${group.shopId}`)
}

const formatMoney = (value) => Number(value || 0).toFixed(2)

// 距起送价还差多少，<= 0 表示已达到
const shortAmount = (group) => Number(group.minOrderAmount || 0) - Number(group.totalAmount || 0)

onMounted(loadCart)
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
.ok {
  color: #0f9860;
}
.cart-list {
  display: grid;
  gap: 16px;
}
.shop-head,
.summary {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.summary-amount {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.shop-head h2 {
  margin: 0;
  font-size: 18px;
}
.cart-item {
  display: grid;
  grid-template-columns: 96px 1fr auto;
  gap: 16px;
  align-items: center;
  padding: 16px 0;
  border-top: 1px solid #ebeef5;
}
.item-image {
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
.item-image img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.item-info h3 {
  margin: 0 0 8px;
  font-size: 16px;
}
.meta,
.quantity {
  color: var(--app-muted);
  font-size: 14px;
}
.item-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  justify-content: flex-end;
}
.summary {
  padding-top: 16px;
  border-top: 1px solid #ebeef5;
  font-weight: 700;
}
@media (max-width: 760px) {
  .header {
    display: block;
  }
  .cart-item {
    grid-template-columns: 1fr;
  }
  .shop-head,
  .summary,
  .item-actions {
    align-items: flex-start;
    justify-content: flex-start;
    flex-direction: column;
  }
}
</style>
