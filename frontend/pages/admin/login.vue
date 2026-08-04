<script setup lang="ts">
import AdminLoginForm from '../../components/admin/AdminLoginForm.vue'

definePageMeta({ layout: false })
const route = useRoute()
const redirect = computed(() => typeof route.query.redirect === 'string' ? route.query.redirect : undefined)
const passwordChanged = computed(() => route.query.passwordChanged === '1')
useHead({ title: 'Admin sign in | ntagging', meta: [{ name: 'robots', content: 'noindex,nofollow' }] })
</script>

<template>
  <main class="admin-login-page"><section class="admin-login-card"><img src="/images/ntagging-logo.png" alt="ntagging"><p class="admin-kicker">Administration</p><h1>Sign in</h1><p>Use your administrator account to manage catalogue content and inquiries.</p><div v-if="passwordChanged" class="form-message form-message--success" role="status">Your password has been changed. Sign in with the new password.</div><AdminLoginForm :redirect="redirect" /><a href="/">Return to website</a></section></main>
</template>
