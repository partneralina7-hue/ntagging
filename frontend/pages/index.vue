<script setup lang="ts">
import ProductCard from '../components/catalog/ProductCard.vue'
import { useCatalogService } from '../services/catalog'

const catalog = useCatalogService()
const { data: categories, error: categoryError, status: categoryStatus, refresh: refreshCategories } = await useAsyncData(
  'home-categories', () => catalog.getCategories()
)
const { data: productPage, error: productError, status: productStatus, refresh: refreshProducts } = await useAsyncData(
  'home-featured-products', () => catalog.getProducts({ page: 0, size: 8 })
)
const featuredProducts = computed(() => productPage.value?.records.filter(item => item.featured) ?? [])

usePageSeo({
  title: 'Electronic Tags, RFID & Wristbands | ntagging',
  description: 'Explore electronic tags, RFID products and wristbands for international B2B product inquiries.',
  path: '/'
})
</script>

<template>
  <div>
    <section class="hero">
      <div class="container hero__grid">
        <div class="hero__content">
          <div class="eyebrow">B2B product sourcing</div>
          <h1>Electronic Tags, RFID &amp; Wristbands for Your Next Project</h1>
          <p class="hero__lead">Explore our published product range, then share your application, specifications and estimated quantity for a focused sourcing conversation.</p>
          <div class="hero__actions">
            <NuxtLink class="button" to="/products">Explore Products</NuxtLink>
            <NuxtLink class="button button--secondary" to="/contact">Get a Quote</NuxtLink>
          </div>
          <div class="hero__contact"><span>Direct project communication</span><a href="mailto:info@ntagging.com">info@ntagging.com</a></div>
        </div>
        <div class="hero__visual" aria-hidden="true">
          <div class="signal signal--one" />
          <div class="signal signal--two" />
          <div class="signal signal--three" />
          <div class="hero__tag"><span>RFID</span><strong>ntagging</strong><small>Connect products with projects</small></div>
        </div>
      </div>
    </section>

    <section class="section">
      <div class="container">
        <div class="section-heading">
          <div><div class="eyebrow">Product range</div><h2>Explore product categories</h2></div>
          <NuxtLink class="text-link" to="/products">Browse all products <span aria-hidden="true">→</span></NuxtLink>
        </div>
        <div v-if="categoryStatus === 'pending'" class="loading-state" role="status">Loading categories…</div>
        <div v-else-if="categoryError" class="error-state" role="alert">
          <p>We could not load product categories.</p><button class="button button--small" type="button" @click="refreshCategories">Retry</button>
        </div>
        <div v-else-if="categories?.length" class="category-grid">
          <NuxtLink v-for="(category, index) in categories" :key="category.id" class="category-card" :to="{ path: '/products', query: { category: category.slug } }">
            <span class="category-card__number">0{{ index + 1 }}</span>
            <span class="category-card__mark" aria-hidden="true">⌁</span>
            <h3>{{ category.name }}</h3><span>View published products <span aria-hidden="true">→</span></span>
          </NuxtLink>
        </div>
        <div v-else class="empty-state"><p>No categories are published yet.</p><NuxtLink class="button button--small" to="/contact">Tell us what you need</NuxtLink></div>
      </div>
    </section>

    <section class="section section--tint">
      <div class="container">
        <div class="section-heading"><div><div class="eyebrow">Selected catalog</div><h2>Featured products</h2></div></div>
        <div v-if="productStatus === 'pending'" class="loading-state" role="status">Loading featured products…</div>
        <div v-else-if="productError" class="error-state" role="alert">
          <p>We could not load featured products.</p><button class="button button--small" type="button" @click="refreshProducts">Retry</button>
        </div>
        <div v-else-if="featuredProducts.length" class="product-grid"><ProductCard v-for="item in featuredProducts" :key="item.id" :product="item" /></div>
        <div v-else class="empty-state"><p>No featured products are published yet.</p><NuxtLink class="button button--small" to="/contact">Start a product inquiry</NuxtLink></div>
      </div>
    </section>

    <section class="section process-section">
      <div class="container">
        <div class="section-heading"><div><div class="eyebrow">How inquiries work</div><h2>A clear path from requirement to conversation</h2></div></div>
        <ol class="process-grid">
          <li><span>01</span><h3>Share your requirements</h3><p>Tell us the product, application, specifications and estimated quantity you are considering.</p></li>
          <li><span>02</span><h3>Review the project context</h3><p>Use email, WhatsApp or your inquiry reference to keep the product discussion focused.</p></li>
          <li><span>03</span><h3>Discuss the next step</h3><p>Continue the conversation around the information relevant to your sourcing project.</p></li>
        </ol>
      </div>
    </section>

    <section class="cta-band"><div class="container cta-band__inner"><div><div class="eyebrow">Have a product in mind?</div><h2>Start your inquiry with ntagging</h2></div><NuxtLink class="button button--light" to="/contact">Get a Quote</NuxtLink></div></section>
  </div>
</template>
