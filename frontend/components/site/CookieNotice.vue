<script setup lang="ts">
const preference = useCookie('ntagging_cookie_notice', {
  maxAge: 60 * 60 * 24 * 365,
  path: '/',
  sameSite: 'lax'
})
const visible = computed(() => preference.value !== 'acknowledged')

function dismiss() {
  preference.value = 'acknowledged'
}
</script>

<template>
  <aside v-if="visible" class="cookie-notice" role="status" aria-label="Cookie notice">
    <p>We use essential and security cookies, plus one preference cookie that remembers this notice. <NuxtLink to="/cookies">Learn about cookies</NuxtLink>.</p>
    <button class="button button--small" type="button" @click="dismiss">Got it</button>
  </aside>
</template>
