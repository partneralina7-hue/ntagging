<script setup lang="ts">
import ProductImage from './ProductImage.vue'

const props = defineProps<{
  mainImageUrl?: string | null
  galleryImages: string[]
  productName: string
}>()

/** 后台可能把主图再次放入图集；在展示边界去除空值与重复 URL，避免用户看到重复缩略图。 */
const images = computed(() => {
  const unique = new Set<string>()
  return [props.mainImageUrl, ...props.galleryImages].flatMap((value) => {
    const normalized = value?.trim()
    if (!normalized || unique.has(normalized)) return []
    unique.add(normalized)
    return [normalized]
  })
})
const selectedIndex = ref(0)
const selectedImage = computed(() => images.value[selectedIndex.value] ?? null)
const lightboxOpen = ref(false)
const zoomButton = ref<HTMLButtonElement | null>(null)
const closeButton = ref<HTMLButtonElement | null>(null)
const lightbox = ref<HTMLElement | null>(null)
let previousBodyOverflow = ''

watch(() => [props.productName, ...images.value], () => {
  // 动态商品路由可能复用组件实例；商品变化时不能沿用上一商品的缩略图索引或打开状态。
  selectedIndex.value = 0
  if (lightboxOpen.value) void closeLightbox()
})

function selectImage(index: number) {
  selectedIndex.value = index
}

async function openLightbox() {
  if (!selectedImage.value) return
  lightboxOpen.value = true
  await nextTick()
  closeButton.value?.focus()
}

async function closeLightbox() {
  if (!lightboxOpen.value) return
  lightboxOpen.value = false
  await nextTick()
  zoomButton.value?.focus()
}

function showRelativeImage(offset: number) {
  if (images.value.length < 2) return
  selectedIndex.value = (selectedIndex.value + offset + images.value.length) % images.value.length
}

function onDocumentKeydown(event: KeyboardEvent) {
  if (!lightboxOpen.value) return
  if (event.key === 'Tab') {
    const controls = Array.from(lightbox.value?.querySelectorAll<HTMLElement>('button:not([disabled])') ?? [])
    if (!controls.length) return
    const firstControl = controls[0]!
    const lastControl = controls[controls.length - 1]!
    const activeElement = document.activeElement
    // aria-modal 不能只做视觉遮罩；首尾循环确保键盘焦点不会落入背后的询盘与联系按钮。
    if (event.shiftKey && (activeElement === firstControl || !lightbox.value?.contains(activeElement))) {
      event.preventDefault()
      lastControl.focus()
    } else if (!event.shiftKey && (activeElement === lastControl || !lightbox.value?.contains(activeElement))) {
      event.preventDefault()
      firstControl.focus()
    }
  } else if (event.key === 'Escape') {
    event.preventDefault()
    void closeLightbox()
  } else if (event.key === 'ArrowLeft') {
    event.preventDefault()
    showRelativeImage(-1)
  } else if (event.key === 'ArrowRight') {
    event.preventDefault()
    showRelativeImage(1)
  }
}

watch(lightboxOpen, (open) => {
  if (typeof document === 'undefined') return
  if (open) {
    previousBodyOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
  } else {
    document.body.style.overflow = previousBodyOverflow
  }
})

onMounted(() => document.addEventListener('keydown', onDocumentKeydown))
onBeforeUnmount(() => {
  document.removeEventListener('keydown', onDocumentKeydown)
  // 路由在大图打开时离开也必须恢复页面滚动，不能把全站遗留为不可滚动状态。
  document.body.style.overflow = previousBodyOverflow
})
</script>

<template>
  <div class="gallery product-gallery">
    <div class="product-gallery__main" data-testid="gallery-main-image">
      <ProductImage :src="selectedImage" :alt="productName" eager />
      <button
        v-if="selectedImage"
        ref="zoomButton"
        class="product-gallery__zoom"
        type="button"
        data-testid="gallery-zoom"
        :aria-label="`Enlarge ${productName} image`"
        @click="openLightbox"
      >
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m21 20-4.35-4.35a8 8 0 1 0-1.41 1.41L19.59 21 21 20ZM5 11a6 6 0 1 1 12 0 6 6 0 0 1-12 0Zm5-3v2H8v2h2v2h2v-2h2v-2h-2V8h-2Z" /></svg>
        <span>Zoom</span>
      </button>
    </div>

    <div v-if="images.length > 1" class="gallery__thumbs" aria-label="Product image thumbnails">
      <button
        v-for="(image, index) in images"
        :key="image"
        class="product-gallery__thumbnail"
        :class="{ 'product-gallery__thumbnail--active': index === selectedIndex }"
        type="button"
        :data-testid="`gallery-thumbnail-${index}`"
        :aria-label="`Show ${productName} image ${index + 1}`"
        :aria-pressed="index === selectedIndex"
        @click="selectImage(index)"
      >
        <ProductImage :src="image" :alt="`${productName} view ${index + 1}`" />
      </button>
    </div>

    <div
      v-if="lightboxOpen && selectedImage"
      ref="lightbox"
      class="product-lightbox"
      role="dialog"
      aria-modal="true"
      :aria-label="`${productName} enlarged image`"
      @click.self="closeLightbox"
    >
      <button ref="closeButton" class="product-lightbox__close" type="button" aria-label="Close enlarged image" @click="closeLightbox">×</button>
      <button v-if="images.length > 1" class="product-lightbox__previous" type="button" aria-label="Previous product image" @click="showRelativeImage(-1)">‹</button>
      <figure>
        <img data-testid="gallery-lightbox-image" :src="selectedImage" :alt="`${productName} enlarged view ${selectedIndex + 1}`">
        <figcaption v-if="images.length > 1">{{ selectedIndex + 1 }} / {{ images.length }}</figcaption>
      </figure>
      <button v-if="images.length > 1" class="product-lightbox__next" type="button" aria-label="Next product image" @click="showRelativeImage(1)">›</button>
    </div>
  </div>
</template>
