<script setup lang="ts">
import { safeAdminRedirect, useAdminService } from '../../services/admin'

const props = defineProps<{ redirect?: string }>()
const { login } = useAdminService()
const username = ref('')
const password = ref('')
const submitting = ref(false)
const errorMessage = ref('')

async function submit() {
  if (submitting.value) return
  errorMessage.value = ''
  if (!username.value.trim() || !password.value) {
    errorMessage.value = 'Enter your username and password.'
    return
  }
  submitting.value = true
  try {
    await login({ username: username.value.trim(), password: password.value })
    password.value = ''
    await navigateTo(safeAdminRedirect(props.redirect), { replace: true })
  } catch (error: unknown) {
    const status = (error as { statusCode?: number }).statusCode
    errorMessage.value = status === 429
      ? 'Too many login attempts. Please try again later.'
      : 'Invalid username or password.'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <form class="admin-login-form" novalidate @submit.prevent="submit">
    <div v-if="errorMessage" class="admin-message admin-message--error" role="alert">{{ errorMessage }}</div>
    <div class="admin-field"><label for="admin-username">Username</label><input id="admin-username" v-model="username" autocomplete="username" required></div>
    <div class="admin-field"><label for="admin-password">Password</label><input id="admin-password" v-model="password" type="password" autocomplete="current-password" required></div>
    <button class="admin-button" type="submit" :disabled="submitting">{{ submitting ? 'Signing in…' : 'Sign in' }}</button>
  </form>
</template>
