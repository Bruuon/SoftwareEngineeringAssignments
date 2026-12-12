<template>
  <div class="customer-page">
    <div class="header">
      <div>
        <span class="eyebrow">CHECKOUT</span>
        <h1>确认订单</h1>
      </div>
      <button type="button" class="action" @click="router.push('/customer/cart')">
        <AppIcon name="arrow-left" :size="15" /> 返回购物车
      </button>
    </div>

    <div v-if="loading" class="state">加载中</div>
    <div v-else-if="loadError" class="state error" role="alert">{{ loadError }}</div>

    <div v-else class="checkout">
      <div class="main-column">
        <section class="panel">
          <div class="section-head">
            <h2>收货地址</h2>
            <button type="button" class="action" @click="router.push('/customer/address')">
              地址管理
            </button>
          </div>
          <p v-if="!addresses.length" class="error">请选择收货地址</p>
          <div v-else class="address-list" role="radiogroup" aria-label="选择收货地址">
            <label
              v-for="address in addresses"
              :key="address.id"
              class="address-option"
              :class="{ selected: selectedAddressId === address.id }"
            >
              <input v-model="selectedAddressId" type="radio" name="address" :value="address.id" />
              <span>
                <strong>{{ address.consignee }}</strong>
                <span class="meta"> · {{ address.phone }}</span>
                <span class="address-line">{{ address.region }} {{ address.addressDetail }}</span>
              </span>
              <span v-if="isDefault(address)" class="pill-tag positive">默认</span>
            </label>
          </div>
        </section>

        <section class="panel">
          <div class="section-head">
            <h2>商品明细</h2>
            <span class="meta">{{ currentCart?.shopName }}</span>
          </div>
          <p v-if="!currentCart" class="error">购物车不可提交</p>
          <template v-else>
            <p v-if="!currentCart.orderable" class="error">
              {{ currentCart.unorderableReason || '购物车不可提交' }}
            </p>
            <div v-for="item in currentCart.items" :key="item.id" class="line-item">
              <div>
                <strong>{{ item.itemName }}</strong>
                <p class="meta">
                  ￥{{ formatMoney(item.unitPrice)
                  }}<template v-if="item.dishFlavor"> · {{ item.dishFlavor }}</template>
                </p>
              </div>
              <span class="meta">×{{ item.quantity }}</span>
              <strong class="numeric">￥{{ formatMoney(item.amount) }}</strong>
            </div>
          </template>
          <el-input v-model="remark" aria-label="订单备注" placeholder="订单备注" />
        </section>
      </div>

      <aside class="panel receipt">
        <h2>订单信息</h2>
        <section>
          <h3>支付方式</h3>
          <MomentsPlanPicker
            v-model="paymentMethod"
            :options="paymentOptions"
            name="paymentMethod"
            aria-label="支付方式"
          />
          <div v-if="insufficient" class="balance-error">
            <span class="error">{{ wallet ? '钱包余额不足' : walletSummary }}</span>
            <button type="button" class="action" @click="router.push('/customer/wallet')">
              {{ wallet ? '去充值' : '去钱包' }}
            </button>
          </div>
        </section>
        <section>
          <h3>红包</h3>
          <p v-if="!couponOptions.length" class="meta">暂无可用红包</p>
          <div v-else class="coupon-options" role="radiogroup" aria-label="选择红包">
            <label class="coupon-option">
              <input v-model="couponCode" name="coupon" type="radio" :value="NO_COUPON" />
              不使用红包
            </label>
            <label v-for="option in couponOptions" :key="option.code" class="coupon-option">
              <input
                v-model="couponCode"
                name="coupon"
                type="radio"
                :value="option.code"
                :disabled="!option.usable"
              />
              <span>{{ option.templateName }}</span>
              <span v-if="option.usable" class="ok">
                {{
                  option.target === 'DELIVERY' ? '免配送费' : `-￥${formatMoney(option.discount)}`
                }}
              </span>
              <span v-else class="error">{{ option.reason }}</span>
            </label>
          </div>
        </section>
        <section>
          <h3>积分抵扣</h3>
          <label class="coupon-option">
            <input v-model="usePoints" type="checkbox" name="usePoints" />
            尽量使用可用积分
          </label>
          <p v-if="usePoints" class="meta">抵扣金额按下单时的可用积分和规则计算。</p>
        </section>
        <div class="bill-row">
          <span>商品金额</span><span>￥{{ formatMoney(currentCart?.totalAmount) }}</span>
        </div>
        <div class="bill-row">
          <span>配送费</span><span>￥{{ formatMoney(currentCart?.deliveryFee) }}</span>
        </div>
        <div v-if="selectedCoupon" class="bill-row">
          <span>红包优惠</span><span class="ok">-￥{{ formatMoney(selectedCoupon.discount) }}</span>
        </div>
        <div class="bill-row bill-total">
          <span>{{ usePoints ? '抵扣前应付' : '应付金额' }}</span>
          <strong>￥{{ formatMoney(payableAmount) }}</strong>
        </div>
        <p v-if="shortAmount > 0" class="error">
          未达起送价，还差 ￥{{ formatMoney(shortAmount) }}
        </p>
        <p v-if="submitError" class="error" role="alert">{{ submitError }}</p>
        <button
          type="button"
          class="action primary submit"
          :disabled="submitting || !canSubmit"
          @click="handleSubmit"
        >
          提交订单 <AppIcon name="arrow-right" :size="17" />
        </button>
      </aside>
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

import AppIcon from '../../components/ui/AppIcon.vue'
import MomentsPlanPicker from '../../components/moments/MomentsPlanPicker.vue'
import './customer.css'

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
const usePoints = ref(false)
const MAX_REQUESTED_POINTS = 2147483647

const currentCart = computed(() =>
  cartGroups.value.find((group) => Number(group.shopId) === shopId.value),
)

// 距起送价还差多少，<= 0 表示已达到
const shortAmount = computed(
  () =>
    Number(currentCart.value?.minOrderAmount || 0) - Number(currentCart.value?.totalAmount || 0),
)

const selectedCoupon = computed(
  () =>
    couponOptions.value.find((option) => option.code === couponCode.value && option.usable) || null,
)

// 实付 = 商品 − 红包 + 配送费；免配送费券的 discount 就是配送费本身，公式不变
const payableAmount = computed(() =>
  Math.max(
    0,
    Number(currentCart.value?.totalAmount || 0) -
      Number(selectedCoupon.value?.discount || 0) +
      Number(currentCart.value?.deliveryFee || 0),
  ),
)

const paymentMethod = ref(1)
const wallet = ref(null)
const walletLoading = ref(true)
const walletSummary = computed(() => {
  if (!wallet.value) {
    return walletLoading.value ? '正在读取钱包余额' : '余额暂不可用'
  }

  const balance = Number(wallet.value.availableBalance || 0)
  const credit = Number(wallet.value.availableCredit || 0)
  return `可用 ￥${formatMoney(balance + credit)} · VIP 透支 ￥${formatMoney(credit)}`
})
const paymentOptions = computed(() => [
  { value: 2, label: '虚拟钱包支付', description: walletSummary.value },
  { value: 1, label: '第三方模拟支付' },
])

const insufficient = computed(
  () =>
    paymentMethod.value === 2 &&
    (!wallet.value ||
      (!usePoints.value && Number(wallet.value.availableBalance) + Number(wallet.value.availableCredit) <
        payableAmount.value)),
)

const canSubmit = computed(() =>
  Boolean(
    !insufficient.value &&
    selectedAddressId.value &&
    currentCart.value &&
    currentCart.value.orderable &&
    shortAmount.value <= 0,
  ),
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
  if (submitting.value || insufficient.value) {
    return
  }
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
      ...(usePoints.value ? { requestedPoints: MAX_REQUESTED_POINTS } : {}),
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
  } finally {
    walletLoading.value = false
  }
})
</script>

<style scoped>
.checkout {
  display: grid;
  align-items: start;
  grid-template-columns: minmax(0, 1.35fr) minmax(330px, 1fr);
  gap: 20px;
}

.main-column,
.address-list,
.coupon-options {
  display: grid;
  gap: 10px;
}

.main-column {
  gap: 20px;
}

.address-option,
.coupon-option,
.balance-error {
  display: flex;
  align-items: center;
  gap: 9px;
}

.address-option {
  padding: 14px;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-control);
  cursor: pointer;
}

.address-option.selected {
  border-color: var(--bg-espresso);
  background: var(--bg-canvas);
}

.address-line {
  display: block;
  margin-top: 3px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.address-option .pill-tag {
  flex: none;
  margin-left: auto;
}

input[type='radio'] {
  accent-color: var(--bg-espresso);
}

.receipt {
  position: sticky;
  top: 86px;
}

.receipt section {
  margin: 20px 0;
}

.receipt h3 {
  margin-bottom: 10px;
  font-size: 14px;
}

.balance-error {
  margin-top: 10px;
  justify-content: space-between;
}

.coupon-option {
  font-size: 13px;
}

.receipt .submit {
  width: 100%;
  height: 50px;
  margin-top: 20px;
}

@media (max-width: 820px) {
  .checkout {
    grid-template-columns: minmax(0, 1fr);
  }

  .receipt {
    position: static;
  }
}
</style>
