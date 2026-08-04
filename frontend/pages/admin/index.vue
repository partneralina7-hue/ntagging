<script setup lang="ts">
definePageMeta({ layout: 'admin', middleware: 'admin-auth' })
useHead({ title: 'Dashboard | ntagging Admin', meta: [{ name: 'robots', content: 'noindex,nofollow' }] })
</script>

<template>
  <div><div class="admin-page-heading"><p class="admin-kicker">Overview</p><h1>Dashboard</h1><p>Choose a management area. Live counts are intentionally omitted because the current API does not provide dashboard statistics.</p></div><div class="admin-dashboard-grid"><NuxtLink to="/admin/categories"><span>01</span><h2>Categories</h2><p>Organize catalogue navigation and publication state.</p></NuxtLink><NuxtLink to="/admin/products"><span>02</span><h2>Products</h2><p>Maintain product content, media, recommendations and SEO.</p></NuxtLink><NuxtLink to="/admin/inquiries"><span>03</span><h2>Inquiries</h2><p>Review customer requests, statuses and internal notes.</p></NuxtLink></div></div>
</template>
