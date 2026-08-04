<script setup lang="ts">
import type { Category, ProductFilters } from '../../types/catalog'

const props = defineProps<{
  categories: Category[]
  initial: ProductFilters
  categoriesLoading?: boolean
  categoriesUnavailable?: boolean
}>()
const emit = defineEmits<{ apply: [filters: ProductFilters] }>()

const keyword = ref(props.initial.keyword ?? '')
const category = ref(props.initial.category ?? '')
const application = ref(props.initial.application ?? '')

watch(() => props.initial, (value) => {
  keyword.value = value.keyword ?? ''
  category.value = value.category ?? ''
  application.value = value.application ?? ''
}, { deep: true })

function apply() {
  emit('apply', {
    keyword: keyword.value.trim(),
    category: category.value,
    application: application.value.trim()
  })
}

function reset() {
  keyword.value = ''
  category.value = ''
  application.value = ''
  apply()
}
</script>

<template>
  <form class="product-filters" aria-label="Product filters" @submit.prevent="apply" @reset.prevent="reset">
    <div class="field">
      <label for="product-keyword">Search products</label>
      <input id="product-keyword" v-model="keyword" type="search" placeholder="Name, SKU or keyword">
    </div>
    <div class="field">
      <label for="product-category">Category</label>
      <select id="product-category" v-model="category" :disabled="categoriesLoading || categoriesUnavailable">
        <option v-if="categoriesUnavailable" value="">Categories unavailable</option>
        <option v-else-if="categoriesLoading" value="">Loading categories…</option>
        <option v-else value="">All categories</option>
        <option v-for="item in categories" :key="item.id" :value="item.slug">{{ item.name }}</option>
      </select>
    </div>
    <div class="field">
      <label for="product-application">Application</label>
      <input id="product-application" v-model="application" type="search" placeholder="e.g. Access Control">
    </div>
    <div class="product-filters__actions">
      <button class="button" type="submit">Apply filters</button>
      <button class="button button--ghost" type="reset">Clear</button>
    </div>
  </form>
</template>
