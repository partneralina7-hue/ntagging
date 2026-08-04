<script setup lang="ts">
import ProductCard from '../../components/catalog/ProductCard.vue'
import ProductFilters from '../../components/catalog/ProductFilters.vue'
import { useCatalogService } from '../../services/catalog'
import type { ProductFilters as Filters } from '../../types/catalog'

const route = useRoute()
const catalog = useCatalogService()
const firstQueryValue = (value: unknown) => Array.isArray(value) ? String(value[0] ?? '') : typeof value === 'string' ? value : ''
const filters = computed<Filters>(() => {
  const requestedPage = Number.parseInt(firstQueryValue(route.query.page), 10)
  return {
    category: firstQueryValue(route.query.category),
    keyword: firstQueryValue(route.query.keyword),
    application: firstQueryValue(route.query.application),
    page: Number.isFinite(requestedPage) && requestedPage > 0 ? requestedPage - 1 : 0,
    size: 12
  }
})
const { data: productPage, error, status, refresh } = await useAsyncData(
  'public-products', () => catalog.getProducts(filters.value), { watch: [() => route.fullPath] }
)
const {
  data: categories,
  error: categoryError,
  status: categoryStatus,
  refresh: refreshCategories
} = await useAsyncData('public-product-categories', () => catalog.getCategories(), { default: () => [] })

function applyFilters(next: Filters) {
  const query: Record<string, string> = {}
  if (next.category) query.category = next.category
  if (next.keyword) query.keyword = next.keyword
  if (next.application) query.application = next.application
  return navigateTo({ path: '/products', query })
}

function pageLink(pageIndex: number) {
  const query: Record<string, string> = {}
  if (filters.value.category) query.category = filters.value.category
  if (filters.value.keyword) query.keyword = filters.value.keyword
  if (filters.value.application) query.application = filters.value.application
  if (pageIndex > 0) query.page = String(pageIndex + 1)
  return { path: '/products', query }
}

usePageSeo({ title: 'Products | ntagging', description: 'Browse published electronic tags, RFID products and wristbands.', path: '/products' })
</script>

<template>
  <div>
    <section class="page-hero page-hero--compact"><div class="container"><div class="eyebrow">Product catalog</div><h1>Products for identification and connected applications</h1><p>Filter the published catalog, then open a product to review its available information and start an inquiry.</p></div></section>
    <section class="section"><div class="container">
      <div v-if="categoryError" class="error-state error-state--compact" role="alert" data-testid="category-error">
        <p>We could not load product categories. Keyword and application filters are still available.</p>
        <button class="button button--small" type="button" @click="refreshCategories">Retry categories</button>
      </div>
      <ProductFilters
        :categories="categories ?? []"
        :initial="filters"
        :categories-loading="categoryStatus === 'pending'"
        :categories-unavailable="Boolean(categoryError)"
        @apply="applyFilters"
      />
      <div v-if="status === 'pending'" class="loading-state" role="status">Loading products…</div>
      <div v-else-if="error" class="error-state" role="alert"><p>We could not load products. Please check your connection and try again.</p><button class="button button--small" type="button" @click="refresh">Retry</button></div>
      <template v-else-if="productPage?.records.length">
        <div class="catalog-summary"><strong>{{ productPage.total }}</strong> published {{ productPage.total === 1 ? 'product' : 'products' }}</div>
        <div class="product-grid"><ProductCard v-for="item in productPage.records" :key="item.id" :product="item" /></div>
        <nav v-if="productPage.totalPages > 1" class="pagination" aria-label="Product pagination">
          <NuxtLink v-if="productPage.page > 0" class="button button--ghost button--small" :to="pageLink(productPage.page - 1)">Previous</NuxtLink><span v-else />
          <span>Page {{ productPage.page + 1 }} of {{ productPage.totalPages }}</span>
          <NuxtLink v-if="productPage.page + 1 < productPage.totalPages" class="button button--ghost button--small" :to="pageLink(productPage.page + 1)">Next</NuxtLink><span v-else />
        </nav>
      </template>
      <div v-else class="empty-state"><h2>No products match your current filters</h2><p>Clear the filters or tell us about the product and application you are sourcing.</p><NuxtLink class="button" to="/contact">Tell us what you need</NuxtLink></div>
    </div></section>
  </div>
</template>
