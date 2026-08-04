<script setup lang="ts">
import InquiryForm from '../../components/inquiry/InquiryForm.vue'
import ProductCard from '../../components/catalog/ProductCard.vue'
import ProductImage from '../../components/catalog/ProductImage.vue'
import { buildWhatsAppUrl } from '../../composables/useContact'
import { useCatalogService } from '../../services/catalog'

const route = useRoute()
const requestUrl = useRequestURL()
const catalog = useCatalogService()
const slug = computed(() => String(route.params.slug ?? ''))
const { data: product, error, status, refresh } = await useAsyncData(
  `product-${slug.value}`, () => catalog.getProduct(slug.value), { watch: [slug] }
)
const { data: relatedPage } = await useAsyncData(`related-${slug.value}`, async () => {
  if (!product.value) return { records: [], total: 0, page: 0, size: 4, totalPages: 0 }
  return catalog.getProducts({ category: product.value.categorySlug, page: 0, size: 4 })
})
const relatedProducts = computed(() => relatedPage.value?.records.filter(item => item.id !== product.value?.id).slice(0, 3) ?? [])
const whatsappUrl = computed(() => product.value ? buildWhatsAppUrl({
  productName: product.value.name,
  sku: product.value.sku,
  pageUrl: new URL(route.fullPath, requestUrl.origin).toString()
}) : buildWhatsAppUrl())

useSeoMeta({
  title: () => product.value?.seoTitle || product.value?.name || 'Product | ntagging',
  description: () => product.value?.seoDescription || product.value?.summary || 'Review product information and start an inquiry with ntagging.'
})
</script>

<template>
  <div>
    <div v-if="status === 'pending'" class="container loading-state loading-state--page" role="status">Loading product details…</div>
    <div v-else-if="error || !product" class="container error-state error-state--page" role="alert"><h1>Product information is unavailable</h1><p>We could not load this product. It may no longer be published.</p><div><button class="button button--small" type="button" @click="refresh">Retry</button> <NuxtLink class="button button--ghost button--small" to="/products">Back to products</NuxtLink></div></div>
    <template v-else>
      <section class="product-detail"><div class="container">
        <nav class="breadcrumbs" aria-label="Breadcrumb"><NuxtLink to="/">Home</NuxtLink><span aria-hidden="true">/</span><NuxtLink to="/products">Products</NuxtLink><span aria-hidden="true">/</span><span aria-current="page">{{ product.name }}</span></nav>
        <div class="product-detail__grid">
          <div class="gallery">
            <ProductImage :src="product.mainImageUrl" :alt="product.name" eager />
            <div v-if="product.galleryImages.length" class="gallery__thumbs">
              <ProductImage v-for="(image, index) in product.galleryImages" :key="image" :src="image" :alt="`${product.name} view ${index + 2}`" />
            </div>
          </div>
          <div class="product-detail__content"><div class="eyebrow">{{ product.categoryName }}</div><h1>{{ product.name }}</h1><p class="product-detail__sku">SKU: {{ product.sku }}</p><p class="product-detail__summary">{{ product.summary }}</p>
            <div v-if="product.applications.length" class="chip-list"><span v-for="item in product.applications" :key="item" class="chip">{{ item }}</span></div>
            <div class="product-detail__actions"><a class="button" :href="whatsappUrl" data-testid="product-whatsapp" target="_blank" rel="noopener noreferrer">Contact Us on WhatsApp</a><a class="button button--ghost" href="#product-inquiry">Send an inquiry</a></div>
            <p class="contact-note">Prefer email? <a href="mailto:info@ntagging.com">info@ntagging.com</a></p>
          </div>
        </div>
      </div></section>

      <section class="section section--tint"><div class="container product-information">
        <div><div class="eyebrow">Product overview</div><h2>Details</h2><p class="preserve-lines">{{ product.description }}</p><template v-if="product.features.length"><h3>Features</h3><ul class="feature-list"><li v-for="feature in product.features" :key="feature">{{ feature }}</li></ul></template></div>
        <div><h2>Specifications</h2><dl v-if="Object.keys(product.specifications).length" class="spec-list"><div v-for="(value, name) in product.specifications" :key="name"><dt>{{ name }}</dt><dd>{{ value }}</dd></div></dl><p v-else>Specifications are discussed according to the project context.</p>
          <a v-if="product.documentUrl" class="document-link" :href="product.documentUrl" target="_blank" rel="noopener noreferrer">Open product document <span aria-hidden="true">↗</span></a>
        </div>
      </div></section>

      <section v-if="relatedProducts.length" class="section"><div class="container"><div class="section-heading"><div><div class="eyebrow">More to explore</div><h2>Related products</h2></div></div><div class="product-grid"><ProductCard v-for="item in relatedProducts" :key="item.id" :product="item" /></div></div></section>
      <section id="product-inquiry" class="section section--inquiry"><div class="container"><InquiryForm :product-id="product.id" :product-name="product.name" /></div></section>
    </template>
  </div>
</template>
