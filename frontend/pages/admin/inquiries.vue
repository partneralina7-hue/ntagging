<script setup lang="ts">
import InquiryManager from '../../components/admin/InquiryManager.vue'
definePageMeta({ layout: 'admin', middleware: 'admin-auth' })
useHead({ title: 'Inquiries | ntagging Admin', meta: [{ name: 'robots', content: 'noindex,nofollow' }] })
</script>
<template><div><div class="admin-page-heading"><p class="admin-kicker">Customer requests</p><h1>Inquiries</h1><p>Review customer details, record follow-up status and export the current filtered view.</p></div><InquiryManager /></div></template>
