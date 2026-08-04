<script setup lang="ts">
const props = defineProps<{
  src?: string | null
  alt: string
  eager?: boolean
}>()

const failed = ref(false)
watch(() => props.src, () => { failed.value = false })
</script>

<template>
  <div class="product-image">
    <img
      v-if="src && !failed"
      :src="src"
      :alt="alt"
      :loading="eager ? 'eager' : 'lazy'"
      decoding="async"
      @error="failed = true"
    >
    <div v-else class="product-image__placeholder" role="img" :aria-label="`${alt} image not available`">
      <svg viewBox="0 0 64 64" aria-hidden="true">
        <path d="M18 13h28a6 6 0 0 1 6 6v26a6 6 0 0 1-6 6H18a6 6 0 0 1-6-6V19a6 6 0 0 1 6-6Zm2 10a5 5 0 1 0 0 10 5 5 0 0 0 0-10Zm-1 21h27l-9-12-7 8-4-4-7 8Z" />
      </svg>
      <span>Product image coming soon</span>
    </div>
  </div>
</template>
