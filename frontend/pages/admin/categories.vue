<script setup lang="ts">
import CategoryManager from '../../components/admin/CategoryManager.vue'
definePageMeta({ layout: 'admin', middleware: 'admin-auth' })
useHead({ title: 'Categories | ntagging Admin', meta: [{ name: 'robots', content: 'noindex,nofollow' }] })
</script>
<template><div><div class="admin-page-heading"><p class="admin-kicker">Catalogue</p><h1>Categories</h1><p>Maintain category hierarchy, order and public visibility.</p></div><CategoryManager /></div></template>
