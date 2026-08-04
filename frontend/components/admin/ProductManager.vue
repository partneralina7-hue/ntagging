<script setup lang="ts">
import type { AdminCategory, AdminProduct } from '../../types/admin'
import { useAdminService } from '../../services/admin'

const admin = useAdminService()
const categories = ref<AdminCategory[]>([])
const products = ref<AdminProduct[]>([])
const keyword = ref('')
const categoryId = ref('')
const published = ref('')
const page = ref(0)
const total = ref(0)
const totalPages = ref(0)
const loading = ref(true)
const deletingId = ref<string | null>(null)
const errorMessage = ref('')
const successMessage = ref('')

async function load(resetPage = false) {
  if (resetPage) page.value = 0
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await admin.getProducts({
      keyword: keyword.value, categoryId: categoryId.value,
      published: published.value === '' ? undefined : published.value === 'true', page: page.value, size: 20
    })
    products.value = result.records
    total.value = result.total
    totalPages.value = result.totalPages
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
  } finally { loading.value = false }
}

async function initialize() {
  try {
    categories.value = await admin.getCategories()
    await load()
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
    loading.value = false
  }
}

async function remove(product: AdminProduct) {
  if (deletingId.value || !window.confirm(`Delete product “${product.name}”?`)) return
  deletingId.value = product.id
  try {
    await admin.deleteProduct(product.id)
    successMessage.value = 'Product deleted.'
    await load()
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
  } finally { deletingId.value = null }
}

onMounted(initialize)
</script>

<template>
  <section class="admin-panel">
    <div class="admin-panel-heading"><div><h2>Product catalogue</h2><p>Create, publish and maintain sourcing information.</p></div><NuxtLink class="admin-button" to="/admin/products/new">Create product</NuxtLink></div>
    <form class="admin-filter-bar admin-filter-bar--products" @submit.prevent="load(true)"><div class="admin-field"><label for="products-keyword">Keyword</label><input id="products-keyword" v-model="keyword" placeholder="Name, SKU or slug"></div><div class="admin-field"><label for="products-category">Category</label><select id="products-category" v-model="categoryId"><option value="">All categories</option><option v-for="category in categories" :key="category.id" :value="category.id">{{ category.name }}</option></select></div><div class="admin-field"><label for="products-published">Published</label><select id="products-published" v-model="published"><option value="">All</option><option value="true">Published</option><option value="false">Draft</option></select></div><button class="admin-button" type="submit" :disabled="loading">Filter</button></form>
    <div v-if="errorMessage" class="admin-message admin-message--error" role="alert">{{ errorMessage }}</div><div v-if="successMessage" class="admin-message admin-message--success" role="status">{{ successMessage }}</div>
    <p v-if="loading">Loading products…</p><template v-else><p>{{ total }} products</p><div class="admin-table-wrap"><table><thead><tr><th>Product</th><th>Category</th><th>Visibility</th><th>Order</th><th>Actions</th></tr></thead><tbody><tr v-for="product in products" :key="product.id"><td><strong>{{ product.name }}</strong><br><code>{{ product.sku }}</code><br><small>{{ product.slug }}</small></td><td>{{ product.categoryName }}</td><td>{{ product.published ? 'Published' : 'Draft' }}<br><span v-if="product.featured">Recommended</span></td><td>{{ product.sortOrder }}</td><td class="admin-row-actions"><NuxtLink :to="`/admin/products/${product.id}`" :aria-label="`Edit ${product.name}`">Edit</NuxtLink><button type="button" class="admin-link-button admin-link-button--danger" :disabled="deletingId === product.id" :aria-label="`Delete ${product.name}`" @click="remove(product)">Delete</button></td></tr><tr v-if="!products.length"><td colspan="5">No products found.</td></tr></tbody></table></div><div class="admin-pagination"><button class="admin-button admin-button--secondary" type="button" :disabled="page === 0" @click="page--; load()">Previous</button><span>Page {{ page + 1 }} of {{ Math.max(totalPages, 1) }}</span><button class="admin-button admin-button--secondary" type="button" :disabled="page + 1 >= totalPages" @click="page++; load()">Next</button></div></template>
  </section>
</template>
