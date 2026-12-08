<template>
  <main class="auth-page">
    <section class="auth-card" aria-labelledby="auth-title">
      <div class="auth-masthead">
        <AppBrand />
        <div class="saucer" aria-hidden="true"></div>
      </div>
      <div class="auth-body">
        <header>
          <p class="eyebrow">{{ eyebrow }}</p>
          <h1 id="auth-title">{{ title }}</h1>
        </header>
        <slot />
        <footer class="auth-links">
          <slot name="links" />
        </footer>
      </div>
    </section>
  </main>
</template>

<script setup>
import AppBrand from './AppBrand.vue'

defineProps({
  eyebrow: { type: String, required: true },
  title: { type: String, required: true },
})
</script>

<style scoped>
.auth-page {
  display: grid;
  place-items: center;
  min-height: 100dvh;
  padding: 28px 16px;
  background:
    radial-gradient(ellipse at 50% 34%, var(--accent-amber-soft), transparent 64%), var(--bg-canvas);
}

.auth-card {
  width: min(100%, 438px);
  overflow: hidden;
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-card);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
}

.auth-masthead {
  position: relative;
  display: flex;
  align-items: center;
  height: 80px;
  overflow: hidden;
  padding: 0 32px;
  background: var(--bg-subtle);
}

.saucer {
  position: absolute;
  top: -36px;
  right: -18px;
  width: 122px;
  height: 122px;
  border: 1px solid var(--accent-amber);
  border-radius: 50%;
  background: var(--accent-amber);
}

.saucer::before,
.saucer::after {
  position: absolute;
  inset: 8px;
  border: 1px solid var(--bg-espresso);
  border-radius: 50%;
  content: '';
}

.saucer::after {
  inset: 18px;
}

.auth-body {
  display: grid;
  gap: 22px;
  padding: 28px 32px;
}

.auth-body :deep(.leaf-tabs) {
  width: 100%;
}

.auth-body :deep(.el-form-item) {
  margin-bottom: 18px;
}

.auth-body :deep(.el-form-item__label) {
  height: auto;
  margin-bottom: 6px;
  line-height: 1.5;
}

.auth-body :deep(.el-input__wrapper) {
  min-height: 44px;
}

.auth-body :deep(.auth-submit) {
  width: 100%;
  min-height: 46px;
  margin: 4px 0 0;
  border-radius: var(--radius-pill);
}

.auth-links {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  align-items: center;
  gap: 8px 18px;
  padding-top: 16px;
  border-top: 1px solid var(--border-hairline);
}

.auth-links :deep(a) {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--ink-secondary);
  font-size: 13px;
  text-decoration: none;
}

.auth-links :deep(a:hover) {
  color: var(--ink-primary);
  text-decoration: underline;
}

@media (max-width: 480px) {
  .auth-body {
    padding: 24px;
  }

  .auth-masthead {
    height: 68px;
    padding: 0 24px;
  }
}
</style>
