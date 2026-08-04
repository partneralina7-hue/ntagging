<script setup lang="ts">
import { resetAdminCsrfToken, useAdminService } from '../services/admin'

const admin = useAdminService()
const username = ref('')
const loggingOut = ref(false)
const navOpen = ref(false)

onMounted(async () => {
  try { username.value = (await admin.getSession()).username } catch { username.value = '' }
})
useHead({ meta: [{ name: 'robots', content: 'noindex,nofollow' }] })

async function logout() {
  if (loggingOut.value) return
  loggingOut.value = true
  try { await admin.logout() } finally {
    resetAdminCsrfToken()
    await navigateTo('/admin/login', { replace: true })
  }
}
</script>

<template>
  <div class="admin-shell">
    <a class="skip-link" href="#admin-main">Skip to main content</a>
    <aside id="admin-navigation" class="admin-sidebar" :class="{ 'admin-sidebar--open': navOpen }">
      <NuxtLink class="admin-brand" to="/admin" @click="navOpen = false"><img src="/images/ntagging-logo.png" alt="ntagging"><span>Admin</span></NuxtLink>
      <nav aria-label="Administration"><NuxtLink to="/admin" @click="navOpen = false">Dashboard</NuxtLink><NuxtLink to="/admin/categories" @click="navOpen = false">Categories</NuxtLink><NuxtLink to="/admin/products" @click="navOpen = false">Products</NuxtLink><NuxtLink to="/admin/inquiries" @click="navOpen = false">Inquiries</NuxtLink><NuxtLink to="/admin/password" @click="navOpen = false">Change password</NuxtLink></nav>
      <a class="admin-view-site" href="/" target="_blank" rel="noopener">View website ↗</a>
    </aside>
    <div class="admin-workspace">
      <header class="admin-topbar"><button class="admin-menu-button" type="button" aria-controls="admin-navigation" :aria-expanded="navOpen" aria-label="Toggle administration navigation" @click="navOpen = !navOpen">Menu</button><div><span v-if="username">Signed in as <strong>{{ username }}</strong></span><button class="admin-link-button" type="button" :disabled="loggingOut" @click="logout">{{ loggingOut ? 'Signing out…' : 'Logout' }}</button></div></header>
      <main id="admin-main" class="admin-main" tabindex="-1"><slot /></main>
    </div>
  </div>
</template>
