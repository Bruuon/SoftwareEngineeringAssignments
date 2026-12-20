<template>
  <header class="customer-header">
    <div class="header-inner">
      <RouterLink to="/customer/shops" class="brand-link" aria-label="eleme·lite 浏览店铺">
        <AppBrand />
      </RouterLink>
      <nav class="customer-nav" aria-label="顾客导航">
        <RouterLink
          v-for="item in menu"
          :key="item.to"
          :to="item.to"
          :class="{ active: currentSection === item.to, 'desktop-map-link': item === foodMap }"
          :aria-current="currentSection === item.to ? 'page' : undefined"
          :aria-label="item.label"
          :title="item.label"
        >
          <AppIcon :name="item.icon" :size="16" />
          <span>{{ item.label }}</span>
        </RouterLink>
      </nav>
      <RouterLink
        :to="foodMap.to"
        class="mobile-map-link"
        :class="{ active: currentSection === foodMap.to }"
        :aria-current="currentSection === foodMap.to ? 'page' : undefined"
      >
        <AppIcon :name="foodMap.icon" :size="16" />
        {{ foodMap.label }}
      </RouterLink>
      <SessionActions fallback="顾客" />
    </div>
  </header>
  <main class="customer-content">
    <RouterView :key="route.params.shopId" />
  </main>
  <AgentFloatingDock
    v-if="showAgentDock"
    :class="{ 'menu-dock': route.path.startsWith('/customer/shops/') }"
  />
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import AgentFloatingDock from '@/components/AgentFloatingDock.vue'
import AppBrand from '@/components/ui/AppBrand.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import SessionActions from '@/components/ui/SessionActions.vue'

const route = useRoute()
const foodMap = { to: '/customer/food-map', label: '美食地图', icon: 'map-pin' }
const profileSubRoutes = ['/customer/profile', '/customer/wallet', '/customer/coupons', '/customer/address']
const menu = [
  { to: '/customer/assistant', label: '点餐助手', icon: 'sparkle' },
  { to: '/customer/shops', label: '浏览店铺', icon: 'store' },
  foodMap,
  { to: '/customer/cart', label: '购物车', icon: 'bag' },
  { to: '/customer/orders', label: '我的订单', icon: 'orders' },
  { to: '/customer/profile', label: '个人中心', icon: 'user' },
]

const currentSection = computed(() => {
  if (route.path.startsWith('/customer/checkout/')) {
    return '/customer/cart'
  }
  if (profileSubRoutes.some((prefix) => route.path === prefix || route.path.startsWith(prefix + '/'))) {
    return '/customer/profile'
  }
  return menu.find((item) => route.path === item.to || route.path.startsWith(item.to + '/'))?.to
})

const showAgentDock = computed(
  () =>
    route.path !== '/customer/assistant' &&
    !route.path.startsWith('/customer/checkout/') &&
    !route.path.endsWith('/refund'),
)
</script>

<style scoped>
.customer-header {
  position: sticky;
  top: 0;
  z-index: 30;
  height: 68px;
  border-bottom: 1px solid var(--border-hairline);
  background: rgba(250, 247, 242, 0.86);
  backdrop-filter: blur(14px);
}

.header-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  height: 100%;
  max-width: 1456px;
  margin: auto;
  padding: 0 clamp(14px, 2.2vw, 36px);
}

.brand-link,
.customer-nav a {
  display: inline-flex;
  align-items: center;
  text-decoration: none;
}

.mobile-map-link { display: none; }

.customer-nav {
  display: flex;
  align-items: center;
  padding: 4px;
  border-radius: var(--radius-pill);
  background: var(--bg-subtle);
}

.customer-nav a {
  justify-content: center;
  gap: 7px;
  min-height: 34px;
  padding: 0 clamp(8px, 1vw, 16px);
  border-radius: var(--radius-pill);
  color: var(--ink-secondary);
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
  transition:
    background-color 180ms var(--ease-out),
    color 180ms;
}

.customer-nav a:hover {
  color: var(--ink-primary);
  background: var(--rail-bg);
}

.customer-nav a.active {
  color: var(--on-espresso);
  background: var(--bg-espresso);
}

.customer-content {
  width: 100%;
  max-width: 1160px;
  margin: 0 auto;
  padding: 32px 28px 96px;
}

@media (max-width: 1000px) {
  .menu-dock {
    right: 16px;
    bottom: calc(88px + env(safe-area-inset-bottom));
  }

  .customer-header {
    position: relative;
    height: 60px;
    backdrop-filter: none;
  }

  .header-inner {
    padding-inline: 18px;
  }

  .mobile-map-link {
    display: inline-flex;
    flex-shrink: 0;
    align-items: center;
    gap: 4px;
    min-height: 40px;
    margin-left: auto;
    color: var(--ink-secondary);
    font-size: 13px;
    font-weight: 600;
    text-decoration: none;
  }

  .mobile-map-link.active { color: var(--ink-primary); text-decoration: underline; }

  .customer-content {
    padding: 24px 16px calc(100px + env(safe-area-inset-bottom));
  }

  .customer-nav {
    position: fixed;
    right: 16px;
    bottom: calc(16px + env(safe-area-inset-bottom));
    left: 16px;
    z-index: 40;
    justify-content: space-between;
    height: 60px;
    padding: 6px;
    background: var(--accent-amber);
    box-shadow: var(--shadow-float);
  }

  .customer-nav a {
    flex: 1;
    min-width: 0;
    height: 48px;
    padding: 0;
    color: var(--on-amber);
  }

  .customer-nav a.desktop-map-link { display: none; }

  .customer-nav a.active {
    flex: 0 0 auto;
    padding-inline: clamp(8px, 2.8vw, 18px);
  }

  .customer-nav a:not(.active) span {
    display: none;
  }

  .customer-nav svg {
    width: 19px;
    height: 19px;
  }
}

@media (max-width: 520px) {
  .menu-dock:has(.agent-launch) {
    bottom: calc(148px + env(safe-area-inset-bottom));
  }
}

@media (max-width: 480px) {
  .header-inner { gap: 8px; padding-inline: 12px; }
  .brand-link :deep(.brand) { gap: 6px; font-size: 19px; }
  .brand-link :deep(.brand-mark) { width: 32px; height: 32px; }
  .header-inner :deep(.account-pill) { padding-inline: 8px; }
}

@media (max-width: 360px) {
  .brand-link :deep(.brand > span:last-child) { display: none; }
}
</style>
