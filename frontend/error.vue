<script setup lang="ts">
const props = defineProps<{ error: { statusCode?: number } }>()
const notFound = computed(() => props.error.statusCode === 404)
useHead({ title: () => notFound.value ? 'Page not found | ntagging' : 'Website error | ntagging', meta: [{ name: 'robots', content: 'noindex,nofollow' }] })
</script>

<template>
  <NuxtLayout name="default"><section class="section error-page"><div class="container"><div class="eyebrow">{{ notFound ? '404' : 'Website error' }}</div><h1>{{ notFound ? 'Page not found' : 'Something went wrong' }}</h1><p>{{ notFound ? 'The page you requested does not exist or may have moved.' : 'We could not complete this request. Please try again from a public page.' }}</p><div><NuxtLink class="button" to="/">Return Home</NuxtLink> <NuxtLink class="button button--ghost" to="/products">Browse Products</NuxtLink></div></div></section></NuxtLayout>
</template>
