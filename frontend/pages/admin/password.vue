<script setup lang="ts">
import AdminPasswordForm from '../../components/admin/AdminPasswordForm.vue'

definePageMeta({ layout: 'admin', middleware: 'admin-auth' })
useHead({ title: 'Change password | ntagging Admin', meta: [{ name: 'robots', content: 'noindex,nofollow' }] })
</script>

<template>
  <section class="admin-section"><div class="admin-page-heading"><div><p class="admin-kicker">Account security</p><h1>Change password</h1><p>Changing your password signs out the current administration session.</p></div></div><div class="admin-panel admin-password-panel"><AdminPasswordForm /></div></section>
</template>
