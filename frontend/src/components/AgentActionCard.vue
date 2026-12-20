<script setup>
import { computed, ref } from 'vue'
import { addCartItem } from '../api/cart'
import { claimCoupon } from '../api/coupon'
import { newRequestId } from '../utils/coupon'

const props = defineProps({ card: { type: Object, required: true } })
const busy = ref(false)
const done = ref(false)
const error = ref('')
const added = ref(0)
const coupon = computed(() => props.card.type === 'COUPON_CLAIM_CARD')
const money = (value) => Number(value ?? 0).toFixed(2)
const claimId = newRequestId()

async function confirmAction() {
  if (busy.value || done.value) return
  busy.value = true
  error.value = ''
  try {
    if (coupon.value) {
      await claimCoupon(props.card.templateId, claimId)
    } else {
      const items = props.card.items || []
      while (added.value < items.length) {
        const item = items[added.value]
        await addCartItem({
          itemType: item.itemType,
          productId: item.itemType === 1 ? item.itemId : null,
          setmealId: item.itemType === 2 ? item.itemId : null,
          quantity: item.quantity,
          dishFlavor: item.dishFlavor || null,
        })
        added.value++
      }
    }
    done.value = true
  } catch (cause) {
    error.value = cause.message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <article class="agent-card" :class="{ ticket: coupon }">
    <template v-if="card.type === 'SHOP_JUMP_CARD'">
      <strong>{{ card.shopName }}</strong>
      <p>起送 ￥{{ money(card.minOrderAmount) }} · 配送 ￥{{ money(card.deliveryFee) }}</p>
      <RouterLink :to="'/customer/shops/' + card.shopId">进店点餐</RouterLink>
    </template>
    <template v-else>
      <strong>{{ coupon ? card.name || '推荐红包' : card.shopName }}</strong>
      <p v-if="coupon">
        门槛 ￥{{ money(card.threshold) }} ·
        {{
          card.kind === 'FREE_DELIVERY'
            ? '配送优惠'
            : card.kind === 'DISCOUNT'
              ? Number(card.rate) * 10 + ' 折'
              : '优惠 ￥' + money(card.amount)
        }}
      </p>
      <template v-else>
        <p v-for="(item, index) in card.items" :key="index">
          {{ item.name }} × {{ item.quantity }}
        </p>
        <p>
          <del>￥{{ money(card.originalAmount) }}</del
          >　预计实付 <b>￥{{ money(card.payableAmount) }}</b>
        </p>
        <small v-if="card.coupon">结算时选用{{ card.coupon.name || '推荐红包' }}</small>
      </template>
      <button type="button" :disabled="busy || done || card.claimed" @click="confirmAction">
        {{
          coupon
            ? card.claimed || done
              ? '已领取'
              : '立即领取'
            : done
              ? '已加入购物车 ✓'
              : '一键加购'
        }}
      </button>
      <RouterLink v-if="done && !coupon" :to="'/customer/checkout/' + card.shopId"
        >去结算</RouterLink
      >
      <p v-if="error" role="alert">{{ error }}</p>
    </template>
  </article>
</template>
