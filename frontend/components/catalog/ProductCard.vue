<script setup lang="ts">
import type { ProductSummary } from '../../types/catalog'
import ProductImage from './ProductImage.vue'

defineProps<{ product: ProductSummary }>()
</script>

<template>
  <article class="product-card">
    <NuxtLink class="product-card__image-link" :to="`/products/${product.slug}`">
      <ProductImage :src="product.mainImageUrl" :alt="product.name" />
    </NuxtLink>
    <div class="product-card__body">
      <div class="eyebrow">{{ product.categoryName }}</div>
      <h3><NuxtLink :to="`/products/${product.slug}`">{{ product.name }}</NuxtLink></h3>
      <p class="product-card__sku">SKU: {{ product.sku }}</p>
      <p v-if="product.summary">{{ product.summary }}</p>
      <div v-if="product.applications.length" class="chip-list" aria-label="Applications">
        <span v-for="application in product.applications.slice(0, 2)" :key="application" class="chip">{{ application }}</span>
      </div>
      <NuxtLink class="text-link" :to="`/products/${product.slug}`">View product <span aria-hidden="true">→</span></NuxtLink>
    </div>
  </article>
</template>
