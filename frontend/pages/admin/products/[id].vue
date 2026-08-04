<script setup lang="ts">
import ProductForm from '../../../components/admin/ProductForm.vue'
definePageMeta({ layout: 'admin', middleware: 'admin-auth' })
const route = useRoute()
const productId = computed(() => String(route.params.id))
useHead({ title: 'Edit product | ntagging Admin', meta: [{ name: 'robots', content: 'noindex,nofollow' }] })
</script>
<template><div><div class="admin-page-heading"><p class="admin-kicker">Catalogue</p><h1>Edit product</h1><p>Saved data is reloaded from the server before confirmation.</p></div><ProductForm :product-id="productId" /></div></template>
