<template>
  <div class="page">
    <div class="header">
      <div>
        <h1>确认订单</h1>
        <p>确认收货地址和本店铺购物车商品</p>
      </div>
      <el-button @click="router.push('/customer/cart')">返回购物车</el-button>
    </div>

    <div v-if="loading" class="state">加载中</div>
    <div v-else-if="loadError" class="state error">{{ loadError }}</div>

    <div v-else class="content">
      <section class="main-column">
        <el-card>
          <div class="section-head">
            <h2>收货地址</h2>
            <el-button @click="router.push('/customer/address')">地址管理</el-button>
          </div>
          <div v-if="addresses.length === 0" class="state error">请选择收货地址</div>
          <el-radio-group v-else v-model="selectedAddressId" class="address-list">
            <el-radio
              v-for="address in addresses"
              :key="address.id"
              :label="address.id"
              class="address-option"
            >
              <strong>{{ address.consignee }}</strong>
              <span>{{ address.phone }}</span>
              <span>{{ address.region }} {{ address.addressDetail }}</span>
              <span v-if="isDefault(address)" class="default-tag">默认</span>
            </el-radio>
          </el-radio-group>
        </el-card>

        <el-card>
          <h2>商品明细</h2>
          <div v-if="!currentCart" class="state error">购物车不可提交</div>
          <div v-else>
            <div class="shop-name">{{ currentCart.shopName }}</div>
            <p v-if="!currentCart.orderable" class="error">
              {{ currentCart.unorderableReason || '购物车不可提交' }}
            </p>
            <div v-for="item in currentCart.items" :key="item.id" class="item-row">
              <div>
                <strong>{{ item.itemName }}</strong>
                <p v-if="item.dishFlavor" class="meta">{{ item.dishFlavor }}</p>
              </div>
              <span>￥{{ formatMoney(item.unitPrice) }}</span>
              <span>×{{ item.quantity }}</span>
              <span>￥{{ formatMoney(item.amount) }}</span>
            </div>
          </div>
        </el-card>
      </section>

      <el-card class="summary-card">
        <h2>订单信息</h2>
        <el-form @submit.prevent>
          <el-form-item>
            <el-input v-model="remark" placeholder="订单备注" />
          </el-form-item>
        </el-form>
        <fieldset class="coupon-block">
          <legend>支付方式</legend>
          <label><input v-model="paymentMethod" name="paymentMethod" type="radio" :value="1" />第三方直接支付</label>
          <label><input v-model="paymentMethod" name="paymentMethod" type="radio" :value="2" />虚拟钱包支付</label>
          <p v-if="paymentMethod === 2">余额 ￥{{ formatMoney(wallet?.availableBalance) }}，
            可用透支 ￥{{ formatMoney(wallet?.availableCredit) }}</p>
          <p v-if="insufficient" class="error">钱包余额不足
            <button type="button" @click="router.push('/customer/wallet')">去充值</button>
          </p>
        </fieldset>
        <div class="coupon-block">
          <h3>红包</h3>
          <p v-if="couponOptions.length === 0" class="meta">暂无可用红包</p>
          <div v-else class="coupon-options">
            <el-radio v-model="couponCode" :label="NO_COUPON" class="coupon-option">不使用红包</el-radio>
            <el-radio
              v-for="option in couponOptions"
              :key="option.code"
              v-model="couponCode"
              :label="option.code"
              :disabled="!option.usable"
              class="coupon-option"
            >
              <strong>{{ option.templateName }}</strong>
              <span v-if="option.usable" class="ok">
                {{ option.target === 'DELIVERY' ? '免配送费' : `-￥${formatMoney(option.discount)}` }}
              </span>
              <span v-else class="error">{{ option.reason }}</span>
            </el-radio>
          </div>
        </div>
        <div class="amount-row">
          <span>商品金额</span>
          <span>￥{{ formatMoney(currentCart?.totalAmount) }}</span>
        </div>
        <div class="amount-row">
          <span>配送费</span>
          <span>￥{{ formatMoney(currentCart?.deliveryFee) }}</span>
        </div>
        <div v-if="selectedCoupon" class="amount-row">
          <span>红包优惠</span>
          <span class="ok">-￥{{ formatMoney(selectedCoupon.discount) }}</span>
        </div>
        <div class="total">
          <span>应付金额</span>
          <strong>￥{{ formatMoney(payableAmount) }}</strong>
        </div>
        <div v-if="shortAmount > 0" class="state error">未达起送价，还差 ￥{{ formatMoney(shortAmount) }}</div>
        <div v-if="submitError" class="state error">{{ submitError }}</div>
        <el-button
          type="primary"
          :disabled="submitting || !canSubmit"
          @click="handleSubmit"
        >
          提交订单
        </el-button>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { getWallet } from '../../api/wallet' 
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getAddresses } from '../../api/address'
import { getCartItems } from '../../api/cart'
import { createOrder } from '../../api/order'
import { getCouponOptions } from '../../api/coupon'

const route = useRoute()
const router = useRouter()
const shopId = computed(() => Number(route.params.shopId))

const loading = ref(false)
const loadError = ref('')
const submitError = ref('')
const submitting = ref(false)
const addresses = ref([])
const cartGroups = ref([])
const selectedAddressId = ref(null)
const remark = ref('')
const NO_COUPON = ''
const couponCode = ref(NO_COUPON)
const couponOptions = ref([])

const currentCart = computed(() =>
  cartGroups.value.find((group) => Number(group.shopId) === shopId.value),
)

// 距起送价还差多少，<= 0 表示已达到
const shortAmount = computed(() =>
  Number(currentCart.value?.minOrderAmount || 0) - Number(currentCart.value?.totalAmount || 0),
)

const selectedCoupon = computed(() =>
  couponOptions.value.find((option) => option.code === couponCode.value && option.usable) || null,
)

// 实付 = 商品 − 红包 + 配送费；免配送费券的 discount 就是配送费本身，公式不变
const payableAmount = computed(() =>
  Math.max(
    0,
    Number(currentCart.value?.totalAmount || 0)
      - Number(selectedCoupon.value?.discount || 0)
      + Number(currentCart.value?.deliveryFee || 0),
  ),
)

const paymentMethod = ref(1)
const wallet = ref(null)
const insufficient = computed(() => paymentMethod.value === 2 && (!wallet.value ||
  Number(wallet.value.availableBalance) + Number(wallet.value.availableCredit) < payableAmount.value))

const canSubmit = computed(() =>
  Boolean(!insufficient.value && selectedAddressId.value && currentCart.value && currentCart.value.orderable && shortAmount.value <= 0),
)

const isDefault = (address) => address.isDefault === 1 || address.isDefault === true

const selectInitialAddress = () => {
  const defaultAddress = addresses.value.find(isDefault)
  selectedAddressId.value = defaultAddress?.id || addresses.value[0]?.id || null
}

const loadPage = async () => {
  loading.value = true
  loadError.value = ''
  submitError.value = ''
  try {
    const [addressList, groups] = await Promise.all([getAddresses(), getCartItems()])
    addresses.value = addressList || []
    cartGroups.value = groups || []
    selectInitialAddress()
    await loadCouponOptions()
  } catch (error) {
    loadError.value = error?.message || '确认订单加载失败'
    addresses.value = []
    cartGroups.value = []
  } finally {
    loading.value = false
  }
}

// 红包加载失败不阻塞下单，只是没得选
const loadCouponOptions = async () => {
  try {
    couponOptions.value = (await getCouponOptions(shopId.value)) || []
  } catch {
    couponOptions.value = []
  }
}

const normalizeText = (value) => {
  const text = String(value || '').trim()
  return text || null
}

const handleSubmit = async () => {
  submitError.value = ''
  if (submitting.value || insufficient.value) return
  if (!selectedAddressId.value) {
    submitError.value = '请选择收货地址'
    return
  }
  if (!currentCart.value || !currentCart.value.orderable) {
    submitError.value = currentCart.value?.unorderableReason || '购物车不可提交'
    return
  }
  if (shortAmount.value > 0) {
    submitError.value = `未达起送价，还差 ￥${formatMoney(shortAmount.value)}`
    return
  }

  submitting.value = true
  try {
    const order = await createOrder({
      paymentMethod: paymentMethod.value,
      shopId: shopId.value,
      addressId: selectedAddressId.value,
      remark: normalizeText(remark.value),
      couponCode: selectedCoupon.value ? selectedCoupon.value.code : null,
    })
    router.push(`/customer/orders/${order.id}`)
  } catch (error) {
    submitError.value = error?.message || '下单失败'
  } finally {
    submitting.value = false
  }
}

const formatMoney = (value) => Number(value || 0).toFixed(2)

onMounted(async () => {
  await loadPage()
  try {
    wallet.value = (await getWallet()).balance
  } catch {
    wallet.value = null
  }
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
.content {
  display: grid;
  grid-template-columns: 1fr 320px;
  gap: 16px;
  align-items: flex-start;
}
.main-column,
.address-list {
  display: grid;
  gap: 16px;
}
.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
h2 {
  margin: 0 0 16px;
  font-size: 18px;
}
.section-head h2 {
  margin: 0;
}
.address-option {
  display: block;
  line-height: 1.8;
  white-space: normal;
}
.address-option span {
  margin-left: 10px;
}
.shop-name {
  font-weight: 700;
  margin-bottom: 12px;
}
.item-row {
  display: grid;
  grid-template-columns: 1fr 90px 60px 90px;
  gap: 10px;
  padding: 12px 0;
  border-top: 1px solid #ebeef5;
  align-items: center;
}
.meta {
  margin: 6px 0 0;
  color: var(--app-muted);
  font-size: 13px;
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
.default-tag {
  display: inline-block;
  background: #eaf8ef;
  color: #0f9860;
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 999px;
}
.summary-card {
  position: sticky;
  top: 16px;
}
.amount-row {
  display: flex;
  justify-content: space-between;
  color: var(--app-muted);
  margin-bottom: 8px;
}
.coupon-block { margin-bottom: 12px; }
.coupon-block h3 { margin: 0 0 8px; font-size: 14px; }
.coupon-options { display: flex; flex-direction: column; gap: 6px; }
.coupon-option { display: flex; gap: 8px; align-items: center; }
.ok { color: #0f9860; }
.error { color: #f56c6c; }
.total {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: 16px 0;
}
.total strong {
  color: #e07900;
  font-size: 20px;
}
@media (max-width: 860px) {
  .header,
  .content {
    display: block;
  }
  .summary-card {
    position: static;
    margin-top: 16px;
  }
  .item-row {
    grid-template-columns: 1fr 70px;
  }
}
</style>
