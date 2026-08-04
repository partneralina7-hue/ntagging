<script setup lang="ts">
import ProductForm from '../../../components/admin/ProductForm.vue'
definePageMeta({ layout: 'admin', middleware: 'admin-auth' })
useHead({ title: 'Create product | ntagging Admin', meta: [{ name: 'robots', content: 'noindex,nofollow' }] })
</script>
<template><div><div class="admin-page-heading"><p class="admin-kicker">Catalogue</p><h1>Create product</h1><p>Complete the sourcing content and choose whether the product is ready for publication.</p></div><ProductForm /></div></template>
