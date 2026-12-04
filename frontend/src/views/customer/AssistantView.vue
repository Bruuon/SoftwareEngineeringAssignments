<script setup>
import { onMounted, ref } from 'vue'
import AgentConversation from '../../components/AgentConversation.vue'
import { getCartItems } from '../../api/cart'
import { getMyCoupons } from '../../api/coupon'
import '../../assets/agent.css'

const chat = ref(null)
const prompts = ref([])
const cart = ref([])
const coupons = ref([])
const error = ref('')
onMounted(async () => {
  try {
    const [groups, offers] = await Promise.all([getCartItems(), getMyCoupons('unused')])
    cart.value = groups || []
    coupons.value = offers || []
  } catch (cause) {
    error.value = cause.message
  }
})
</script>

<template>
  <main class="agent-page">
    <aside class="agent-summary">
      <h1>用餐计划</h1>
      <div class="agent-prompts">
        <button v-for="prompt in prompts" :key="prompt" @click="chat.ask(prompt)">
          {{ prompt }}
        </button>
      </div>
      <RouterLink to="/customer/cart">购物车</RouterLink>
      <p v-if="!cart.length">购物车为空</p>
      <p v-for="group in cart" :key="group.shopId">
        {{ group.shopName }} · ￥{{ group.totalAmount }}
      </p>
      <RouterLink to="/customer/coupons">可用红包 · {{ coupons.length }}</RouterLink>
      <p v-for="coupon in coupons.slice(0, 4)" :key="coupon.code">{{ coupon.templateName }}</p>
      <p v-if="error" role="alert">{{ error }}</p>
    </aside>
    <AgentConversation ref="chat" full @ready="(state) => (prompts = state.suggestedPrompts)" />
  </main>
</template>
