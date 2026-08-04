<script setup lang="ts">
import type { AdminCategory, AdminProduct, AdminProductInput, UploadPurpose } from '../../types/admin'
import { useAdminService } from '../../services/admin'

const props = defineProps<{ productId?: string }>()
const admin = useAdminService()
const categories = ref<AdminCategory[]>([])
const loading = ref(Boolean(props.productId))
const saving = ref(false)
const uploading = reactive({ main: false, gallery: false, document: false })
const errorMessage = ref('')
const successMessage = ref('')
const featureLines = ref('')
const applicationLines = ref('')
const specs = ref<Array<{ key: string, value: string }>>([{ key: '', value: '' }])
type RequiredField = 'categoryId' | 'sku' | 'name' | 'slug'
const fieldErrors = reactive<Record<RequiredField, string>>({ categoryId: '', sku: '', name: '', slug: '' })

const form = reactive<AdminProductInput>({
  categoryId: '', sku: '', name: '', slug: '', summary: '', description: '', mainImageUrl: '', galleryImages: [],
  features: [], specifications: {}, applications: [], documentUrl: '', featured: false, sortOrder: 0, published: false,
  seoTitle: '', seoDescription: ''
})

function lineValues(value: string) {
  return value.split(/\r?\n/).map(item => item.trim()).filter(Boolean)
}

function applyProduct(product: AdminProduct) {
  Object.assign(form, {
    categoryId: product.categoryId, sku: product.sku, name: product.name, slug: product.slug,
    summary: product.summary || '', description: product.description || '', mainImageUrl: product.mainImageUrl || '',
    galleryImages: [...(product.galleryImages || [])], features: [...(product.features || [])],
    specifications: { ...(product.specifications || {}) }, applications: [...(product.applications || [])],
    documentUrl: product.documentUrl || '', featured: product.featured, sortOrder: product.sortOrder,
    published: product.published, seoTitle: product.seoTitle || '', seoDescription: product.seoDescription || ''
  })
  featureLines.value = form.features.join('\n')
  applicationLines.value = form.applications.join('\n')
  specs.value = Object.entries(form.specifications).map(([key, value]) => ({ key, value }))
  if (!specs.value.length) specs.value = [{ key: '', value: '' }]
}

async function loadProduct(id: string) {
  const product = await admin.getProduct(id)
  applyProduct(product)
}

async function initialize() {
  loading.value = true
  try {
    categories.value = await admin.getCategories()
    if (props.productId) await loadProduct(props.productId)
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
  } finally {
    loading.value = false
  }
}

function validate(): string {
  Object.assign(fieldErrors, { categoryId: '', sku: '', name: '', slug: '' })
  if (!form.categoryId) fieldErrors.categoryId = 'Category is required.'
  if (!form.sku.trim()) fieldErrors.sku = 'SKU is required.'
  if (!form.name.trim()) fieldErrors.name = 'Name is required.'
  if (!form.slug.trim()) fieldErrors.slug = 'Slug is required.'
  else if (!/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(form.slug.trim())) fieldErrors.slug = 'Slug must use lowercase letters, numbers and single hyphens.'
  return Object.values(fieldErrors).filter(Boolean).join(' ')
}

function buildBody(): AdminProductInput {
  const specifications: Record<string, string> = {}
  specs.value.forEach((entry) => {
    const key = entry.key.trim()
    const value = entry.value.trim()
    if (key && value) specifications[key] = value
  })
  return {
    categoryId: form.categoryId,
    sku: form.sku.trim(), name: form.name.trim(), slug: form.slug.trim(), summary: form.summary.trim(),
    description: form.description.trim(), mainImageUrl: form.mainImageUrl, galleryImages: [...form.galleryImages],
    features: lineValues(featureLines.value), specifications, applications: lineValues(applicationLines.value),
    documentUrl: form.documentUrl, featured: form.featured, sortOrder: Number(form.sortOrder) || 0,
    published: form.published, seoTitle: form.seoTitle.trim(), seoDescription: form.seoDescription.trim()
  }
}

async function save() {
  if (saving.value) return
  errorMessage.value = validate()
  successMessage.value = ''
  if (errorMessage.value) return
  saving.value = true
  try {
    const result = props.productId
      ? await admin.updateProduct(props.productId, buildBody())
      : await admin.createProduct(buildBody())
    // 必须以服务端 GET 结果为事实源，不能把本地表单或写接口响应当作最终状态。
    await loadProduct(result.id)
    successMessage.value = 'Product saved and reloaded from the server.'
    if (!props.productId) await navigateTo(`/admin/products/${encodeURIComponent(result.id)}`, { replace: true })
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
  } finally {
    saving.value = false
  }
}

async function uploadFile(event: Event, purpose: UploadPurpose, target: 'main' | 'gallery' | 'document') {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files || [])
  if (!files.length || uploading[target]) return
  if (target === 'gallery' && form.galleryImages.length + files.length > 12) {
    errorMessage.value = 'Gallery supports up to 12 images.'
    input.value = ''
    return
  }
  uploading[target] = true
  errorMessage.value = ''
  try {
    for (const file of files) {
      const result = await admin.upload(file, purpose)
      if (target === 'main') form.mainImageUrl = result.url
      else if (target === 'document') form.documentUrl = result.url
      else form.galleryImages.push(result.url)
    }
  } catch (error: unknown) {
    errorMessage.value = (error as Error).message
  } finally {
    uploading[target] = false
    input.value = ''
  }
}

function moveGallery(index: number, offset: number) {
  const destination = index + offset
  if (destination < 0 || destination >= form.galleryImages.length) return
  const images = [...form.galleryImages]
  ;[images[index], images[destination]] = [images[destination]!, images[index]!]
  form.galleryImages = images
}

function addSpec() { specs.value.push({ key: '', value: '' }) }
function removeSpec(index: number) {
  specs.value.splice(index, 1)
  if (!specs.value.length) addSpec()
}

onMounted(initialize)
</script>

<template>
  <section class="admin-panel admin-product-form-panel">
    <p v-if="loading">Loading product…</p>
    <form v-else novalidate @submit.prevent="save">
      <div v-if="errorMessage" class="admin-message admin-message--error" role="alert">{{ errorMessage }}</div>
      <div v-if="successMessage" class="admin-message admin-message--success" role="status">{{ successMessage }}</div>

      <fieldset><legend>Core information</legend><div class="admin-form-grid">
        <div class="admin-field"><label for="product-category">Category *</label><select id="product-category" v-model="form.categoryId" required :aria-invalid="Boolean(fieldErrors.categoryId)" aria-describedby="product-category-error"><option value="">Select a category</option><option v-for="category in categories" :key="category.id" :value="category.id">{{ category.name }}{{ category.published ? '' : ' (draft)' }}</option></select><p v-if="fieldErrors.categoryId" id="product-category-error" class="admin-field-error">{{ fieldErrors.categoryId }}</p></div>
        <div class="admin-field"><label for="product-sku">SKU *</label><input id="product-sku" v-model="form.sku" required maxlength="100" :aria-invalid="Boolean(fieldErrors.sku)" aria-describedby="product-sku-error"><p v-if="fieldErrors.sku" id="product-sku-error" class="admin-field-error">{{ fieldErrors.sku }}</p></div>
        <div class="admin-field"><label for="product-name">Name *</label><input id="product-name" v-model="form.name" required maxlength="255" :aria-invalid="Boolean(fieldErrors.name)" aria-describedby="product-name-error"><p v-if="fieldErrors.name" id="product-name-error" class="admin-field-error">{{ fieldErrors.name }}</p></div>
        <div class="admin-field"><label for="product-slug">Slug *</label><input id="product-slug" v-model="form.slug" required pattern="[a-z0-9]+(?:-[a-z0-9]+)*" maxlength="200" :aria-invalid="Boolean(fieldErrors.slug)" aria-describedby="product-slug-error"><p v-if="fieldErrors.slug" id="product-slug-error" class="admin-field-error">{{ fieldErrors.slug }}</p></div>
        <div class="admin-field admin-field--wide"><label for="product-summary">Summary</label><textarea id="product-summary" v-model="form.summary" rows="3" maxlength="1000" /></div>
        <div class="admin-field admin-field--wide"><label for="product-description">Description</label><textarea id="product-description" v-model="form.description" rows="8" /></div>
        <div class="admin-field"><label for="product-sort">Sort order</label><input id="product-sort" v-model.number="form.sortOrder" type="number"></div>
        <div class="admin-check-group"><label class="admin-check"><input v-model="form.featured" type="checkbox"> Recommended product</label><label class="admin-check"><input v-model="form.published" type="checkbox"> Published</label></div>
      </div></fieldset>

      <fieldset><legend>Features, applications and specifications</legend><div class="admin-form-grid">
        <div class="admin-field"><label for="product-features">Features (one per line)</label><textarea id="product-features" v-model="featureLines" rows="6" /></div>
        <div class="admin-field"><label for="product-applications">Applications (one per line)</label><textarea id="product-applications" v-model="applicationLines" rows="6" /></div>
        <div class="admin-field admin-field--wide"><span class="admin-label">Specifications</span><div v-for="(spec, index) in specs" :key="index" class="spec-row"><input v-model="spec.key" :data-test="`spec-key-${index}`" :aria-label="`Specification ${index + 1} name`" placeholder="Name"><input v-model="spec.value" :data-test="`spec-value-${index}`" :aria-label="`Specification ${index + 1} value`" placeholder="Value"><button type="button" class="admin-link-button admin-link-button--danger" :aria-label="`Remove specification ${index + 1}`" @click="removeSpec(index)">Remove</button></div><button type="button" class="admin-button admin-button--secondary admin-button--small" @click="addSpec">Add specification</button></div>
      </div></fieldset>

      <fieldset><legend>Images and document</legend><div class="admin-form-grid">
        <div class="admin-field"><label for="main-image-upload">Main image</label><input id="main-image-upload" type="file" accept="image/jpeg,image/png,image/webp" :disabled="uploading.main" @change="uploadFile($event, 'PRODUCT_IMAGE', 'main')"><a v-if="form.mainImageUrl" :href="form.mainImageUrl" target="_blank" rel="noopener">View current main image</a></div>
        <div class="admin-field"><label for="document-upload">Product PDF</label><input id="document-upload" type="file" accept="application/pdf" :disabled="uploading.document" @change="uploadFile($event, 'PRODUCT_DOCUMENT', 'document')"><a v-if="form.documentUrl" :href="form.documentUrl" target="_blank" rel="noopener">View current document</a></div>
        <div class="admin-field admin-field--wide"><label for="gallery-upload">Gallery images (maximum 12)</label><input id="gallery-upload" type="file" accept="image/jpeg,image/png,image/webp" multiple :disabled="uploading.gallery || form.galleryImages.length >= 12" @change="uploadFile($event, 'PRODUCT_IMAGE', 'gallery')"><ol class="gallery-editor"><li v-for="(image, index) in form.galleryImages" :key="`${image}-${index}`"><a :href="image" target="_blank" rel="noopener">Image {{ index + 1 }}</a><div><button type="button" class="admin-link-button" :disabled="index === 0" :data-test="`gallery-up-${index}`" :aria-label="`Move image ${index + 1} up`" @click="moveGallery(index, -1)">Up</button><button type="button" class="admin-link-button" :disabled="index === form.galleryImages.length - 1" :data-test="`gallery-down-${index}`" :aria-label="`Move image ${index + 1} down`" @click="moveGallery(index, 1)">Down</button><button type="button" class="admin-link-button admin-link-button--danger" :aria-label="`Remove image ${index + 1}`" @click="form.galleryImages.splice(index, 1)">Remove</button></div></li></ol></div>
      </div></fieldset>

      <fieldset><legend>Search metadata</legend><div class="admin-form-grid"><div class="admin-field"><label for="product-seo-title">SEO title</label><input id="product-seo-title" v-model="form.seoTitle" maxlength="255"></div><div class="admin-field"><label for="product-seo-description">SEO description</label><textarea id="product-seo-description" v-model="form.seoDescription" rows="3" maxlength="1000" /></div></div></fieldset>
      <div class="admin-actions"><button class="admin-button" type="submit" :disabled="saving || uploading.main || uploading.gallery || uploading.document">{{ saving ? 'Saving…' : 'Save product' }}</button><NuxtLink class="admin-button admin-button--secondary" to="/admin/products">Back to products</NuxtLink></div>
    </form>
  </section>
</template>
