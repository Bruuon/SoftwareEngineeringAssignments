<template>
  <div class="workspace-layout">
    <aside class="workspace-sidebar">
      <RouterLink :to="menu[0].to" class="workspace-brand">
        <AppBrand />
      </RouterLink>
      <p class="workspace-name">{{ title }}</p>
      <nav ref="navigation" class="workspace-menu" :aria-label="title">
        <RouterLink
          v-for="item in menu"
          :key="item.to"
          :to="item.to"
          active-class="active"
          :class="{ active: route.path.startsWith(item.to + '/') }"
          :aria-current="route.path.startsWith(item.to + '/') ? 'location' : undefined"
        >
          <AppIcon :name="item.icon" :size="17" />
          {{ item.label }}
        </RouterLink>
      </nav>
      <SessionActions class="workspace-session" :fallback="accountLabel" :login-path="loginPath" />
    </aside>
    <main class="workspace-main">
      <RouterView />
    </main>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import AppBrand from '@/components/ui/AppBrand.vue'
import AppIcon from '@/components/ui/AppIcon.vue'
import SessionActions from '@/components/ui/SessionActions.vue'

defineProps({
  menu: { type: Array, required: true },
  title: { type: String, required: true },
  accountLabel: { type: String, required: true },
  loginPath: { type: String, default: '/login' },
})

const route = useRoute()
const navigation = ref(null)

function revealCurrentLink() {
  const nav = navigation.value
  if (!nav || nav.scrollWidth <= nav.clientWidth) {
    return
  }
  const link = nav.querySelector('[aria-current]')
  if (!link) {
    return
  }

  const bounds = nav.getBoundingClientRect()
  const current = link.getBoundingClientRect()
  if (current.left < bounds.left) {
    nav.scrollLeft += current.left - bounds.left
  }
  if (current.right > bounds.right) {
    nav.scrollLeft += current.right - bounds.right
  }
}

onMounted(revealCurrentLink)
watch(() => route.path, revealCurrentLink, { flush: 'post' })
</script>

<style scoped>
.workspace-layout {
  display: grid;
  grid-template-columns: 232px minmax(0, 1fr);
  min-height: 100vh;
}

.workspace-sidebar {
  position: sticky;
  top: 0;
  display: flex;
  flex-direction: column;
  height: 100dvh;
  padding: 30px 16px 18px;
  border-right: 1px solid var(--border-hairline);
  background: var(--bg-subtle);
}

.workspace-brand {
  width: fit-content;
  margin-left: 10px;
  text-decoration: none;
}

.workspace-name {
  margin: 28px 14px 10px;
  color: var(--ink-muted);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.1em;
  text-transform: uppercase;
}

.workspace-menu {
  display: grid;
  align-content: start;
  gap: 4px;
  overflow: auto;
}

.workspace-menu a {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
  height: 42px;
  padding: 0 18px;
  border-radius: 12px;
  color: var(--ink-secondary);
  text-decoration: none;
  font-size: 14px;
  white-space: nowrap;
  transition:
    background-color 180ms var(--ease-out),
    color 180ms var(--ease-out),
    box-shadow 180ms var(--ease-out);
}

.workspace-menu a:hover {
  background: var(--bg-canvas);
  color: var(--ink-primary);
}

.workspace-menu a.active {
  background: var(--bg-surface);
  color: var(--ink-primary);
  font-weight: 700;
  box-shadow: var(--shadow-card);
}

.workspace-menu a.active::before {
  position: absolute;
  left: 6px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--accent-amber);
  content: '';
}

.workspace-session {
  justify-content: space-between;
  margin-top: auto;
  padding: 18px 8px 0;
  border-top: 1px solid var(--border-hairline);
}

.workspace-main {
  width: 100%;
  min-width: 0;
  max-width: 1380px;
  margin: 0 auto;
  padding: 36px clamp(20px, 3vw, 48px) 72px;
}

@media (max-width: 860px) {
  .workspace-layout {
    display: block;
  }

  .workspace-sidebar {
    position: static;
    display: grid;
    grid-template-columns: auto 1fr;
    align-items: center;
    gap: 12px;
    width: 100%;
    height: auto;
    padding: 14px 16px 10px;
    border: 0;
    border-bottom: 1px solid var(--border-hairline);
  }

  .workspace-brand {
    margin: 0;
  }

  .workspace-name {
    display: none;
  }

  .workspace-session {
    grid-row: 1;
    grid-column: 2;
    justify-self: end;
    margin: 0;
    padding: 0;
    border: 0;
  }

  .workspace-menu {
    grid-column: 1 / -1;
    display: flex;
    padding: 2px;
  }

  .workspace-main {
    padding: 24px 16px 48px;
  }
}
</style>
