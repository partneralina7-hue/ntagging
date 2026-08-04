<script setup lang="ts">
import ProductManager from '../../../components/admin/ProductManager.vue'
definePageMeta({ layout: 'admin', middleware: 'admin-auth' })
useHead({ title: 'Products | ntagging Admin', meta: [{ name: 'robots', content: 'noindex,nofollow' }] })
</script>
<template><div><div class="admin-page-heading"><p class="admin-kicker">Catalogue</p><h1>Products</h1></div><ProductManager /></div></template>
