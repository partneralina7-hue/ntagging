<script setup lang="ts">
import InquiryForm from '../../components/inquiry/InquiryForm.vue'
import ProductCard from '../../components/catalog/ProductCard.vue'
import ProductImage from '../../components/catalog/ProductImage.vue'
import { buildWhatsAppUrl } from '../../composables/useContact'
import { useCatalogService } from '../../services/catalog'
import { toProductRouteError } from '../../utils/productPageError'
import { buildProductJsonLd } from '../../utils/seo'

const route = useRoute()
const requestUrl = useRequestURL()
const catalog = useCatalogService()
const slug = computed(() => String(route.params.slug ?? ''))
const productKey = computed(() => `product-${slug.value}`)
const { data: product, error, status, refresh } = await useAsyncData(
  productKey, () => catalog.getProduct(slug.value)
)
// useAsyncData 会把 handler 异常放入 error ref；SSR 必须在页面 setup 阶段重新抛出，
// 才能让 Nitro 返回真实 HTTP 404，而不是渲染一个状态为 200 的错误块。
const initialRouteError = toProductRouteError(error.value)
if (initialRouteError) throw initialRouteError
watch(error, (value) => {
  const routeError = toProductRouteError(value)
  if (routeError) showError(routeError)
})

const relatedKey = computed(() => `related-${product.value?.id ?? slug.value}`)
const {
  data: relatedPage,
  error: relatedError,
  status: relatedStatus,
  refresh: refreshRelated
} = await useAsyncData(relatedKey, async () => {
  if (!product.value) return { records: [], total: 0, page: 0, size: 4, totalPages: 0 }
  return catalog.getProducts({ category: product.value.categorySlug, page: 0, size: 4 })
})
const relatedProducts = computed(() => relatedPage.value?.records.filter(item => item.id !== product.value?.id).slice(0, 3) ?? [])
const whatsappUrl = computed(() => product.value ? buildWhatsAppUrl({
  productName: product.value.name,
  sku: product.value.sku,
  pageUrl: new URL(route.fullPath, requestUrl.origin).toString()
}) : buildWhatsAppUrl())

const productTitle = computed(() => product.value?.seoTitle || product.value?.name || 'Product | ntagging')
const productDescription = computed(() => product.value?.seoDescription || product.value?.summary || 'Review product information and start an inquiry with ntagging.')
const { canonical } = usePageSeo({
  title: productTitle,
  description: productDescription,
  path: computed(() => `/products/${encodeURIComponent(slug.value)}`)
})
const config = useRuntimeConfig()
const productJsonLd = computed(() => product.value ? buildProductJsonLd(String(config.public.siteUrl), {
  name: product.value.name,
  description: productDescription.value,
  sku: product.value.sku,
  categoryName: product.value.categoryName,
  mainImageUrl: product.value.mainImageUrl,
  slug: product.value.slug
}) : '')
useHead(() => ({
  link: [{ rel: 'canonical', href: canonical.value }],
  script: productJsonLd.value ? [{ type: 'application/ld+json', innerHTML: productJsonLd.value }] : []
}))
</script>

<template>
  <div>
    <div v-if="status === 'pending'" class="container loading-state loading-state--page" role="status">Loading product details…</div>
    <div v-else-if="error || !product" class="container error-state error-state--page" role="alert" data-testid="product-error"><h1>Product information is temporarily unavailable</h1><p>We are temporarily unable to load this product. Please try again.</p><div><button class="button button--small" type="button" @click="refresh">Retry</button> <NuxtLink class="button button--ghost button--small" to="/products">Back to products</NuxtLink></div></div>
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

      <section v-if="relatedStatus === 'pending' || relatedError || relatedProducts.length" class="section"><div class="container"><div class="section-heading"><div><div class="eyebrow">More to explore</div><h2>Related products</h2></div></div>
        <div v-if="relatedStatus === 'pending'" class="loading-state" role="status">Loading related products…</div>
        <div v-else-if="relatedError" class="error-state error-state--compact" role="alert" data-testid="related-error"><p>We could not load related products. The main product information remains available.</p><button class="button button--small" type="button" @click="refreshRelated">Retry related products</button></div>
        <div v-else class="product-grid"><ProductCard v-for="item in relatedProducts" :key="item.id" :product="item" /></div>
      </div></section>
      <section id="product-inquiry" class="section section--inquiry"><div class="container"><InquiryForm :product-id="product.id" :product-name="product.name" /></div></section>
    </template>
  </div>
</template>
