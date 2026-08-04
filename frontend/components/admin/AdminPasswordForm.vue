<script setup lang="ts">
import { resetAdminCsrfToken, useAdminService } from '../../services/admin'

const admin = useAdminService()
const submitting = ref(false)
const statusMessage = ref('')
const errorMessage = ref('')
const fields = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })
const errors = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })

function isStrongPassword(password: string): boolean {
  return password.length >= 12 && password.length <= 72
    && /[A-Z]/.test(password) && /[a-z]/.test(password)
    && /\d/.test(password) && /[^A-Za-z0-9]/.test(password)
}

function validate(): boolean {
  errors.currentPassword = fields.currentPassword ? '' : 'Current password is required.'
  errors.newPassword = isStrongPassword(fields.newPassword)
    ? ''
    : 'Use 12 to 72 characters with uppercase, lowercase, a number and a symbol.'
  errors.confirmPassword = fields.confirmPassword === fields.newPassword ? '' : 'Passwords must match.'
  return !errors.currentPassword && !errors.newPassword && !errors.confirmPassword
}

async function submit() {
  if (submitting.value) return
  errorMessage.value = ''
  statusMessage.value = ''
  if (!validate()) return
  submitting.value = true
  try {
    await admin.changePassword({ currentPassword: fields.currentPassword, newPassword: fields.newPassword })
    // 后端已经失效服务器 Session；同时清除内存 CSRF，避免下次登录复用旧安全上下文。
    resetAdminCsrfToken()
    Object.assign(fields, { currentPassword: '', newPassword: '', confirmPassword: '' })
    statusMessage.value = 'Your password has been changed. Redirecting to sign in…'
    await nextTick()
    await navigateTo('/admin/login?passwordChanged=1', { replace: true })
  } catch (error: unknown) {
    const apiError = error as { statusCode?: number, message?: string }
    errorMessage.value = apiError.statusCode === 400 && apiError.message === 'Current password is incorrect.'
      ? 'Current password is incorrect.'
      : apiError.message || 'The password could not be changed. Please try again.'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <form class="admin-form admin-password-form" novalidate @submit.prevent="submit">
    <div v-if="errorMessage" class="form-message form-message--error" role="alert">{{ errorMessage }}</div>
    <div v-if="statusMessage" class="form-message form-message--success" role="status">{{ statusMessage }}</div>
    <div class="field"><label for="current-password">Current password</label><input id="current-password" v-model="fields.currentPassword" type="password" autocomplete="current-password" :aria-invalid="Boolean(errors.currentPassword)" :aria-describedby="errors.currentPassword ? 'current-password-error' : undefined"><p v-if="errors.currentPassword" id="current-password-error" class="field-error">{{ errors.currentPassword }}</p></div>
    <div class="field"><label for="new-password">New password</label><input id="new-password" v-model="fields.newPassword" type="password" autocomplete="new-password" :aria-invalid="Boolean(errors.newPassword)" :aria-describedby="errors.newPassword ? 'new-password-error' : 'new-password-help'"><p id="new-password-help" class="field-help">Use 12 to 72 characters with uppercase, lowercase, a number and a symbol.</p><p v-if="errors.newPassword" id="new-password-error" class="field-error">{{ errors.newPassword }}</p></div>
    <div class="field"><label for="confirm-password">Confirm new password</label><input id="confirm-password" v-model="fields.confirmPassword" type="password" autocomplete="new-password" :aria-invalid="Boolean(errors.confirmPassword)" :aria-describedby="errors.confirmPassword ? 'confirm-password-error' : undefined"><p v-if="errors.confirmPassword" id="confirm-password-error" class="field-error">{{ errors.confirmPassword }}</p></div>
    <button class="button" type="submit" :disabled="submitting">{{ submitting ? 'Changing password…' : 'Change password' }}</button>
  </form>
</template>
