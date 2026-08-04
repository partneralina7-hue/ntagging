<script setup lang="ts">
import type { ApiErrorBody, InquiryRequest } from '../../types/catalog'
import { useCatalogService } from '../../services/catalog'

const props = defineProps<{
  productId?: string
  productName?: string
}>()

const { submitInquiry } = useCatalogService()
const submitting = ref(false)
const errorMessage = ref('')
const referenceNumber = ref('')
const form = reactive<Omit<InquiryRequest, 'productId'>>({
  name: '',
  company: '',
  country: '',
  email: '',
  phone: '',
  quantity: '',
  message: '',
  website: ''
})

function validate(): string {
  if (!form.name.trim() || !form.company.trim() || !form.country.trim() || !form.message.trim()) {
    return 'Please complete all required fields.'
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
    return 'Please enter a valid business email.'
  }
  return ''
}

function clearOrdinaryInputs() {
  Object.assign(form, { name: '', company: '', country: '', email: '', phone: '', quantity: '', message: '', website: '' })
}

async function submit() {
  if (submitting.value) return
  errorMessage.value = validate()
  referenceNumber.value = ''
  if (errorMessage.value) return

  submitting.value = true
  try {
    const response = await submitInquiry({
      productId: props.productId,
      name: form.name.trim(),
      company: form.company.trim(),
      country: form.country.trim(),
      email: form.email.trim(),
      phone: form.phone.trim(),
      quantity: form.quantity.trim(),
      message: form.message.trim(),
      website: form.website
    })
    referenceNumber.value = response.publicNumber
    clearOrdinaryInputs()
  } catch (error: unknown) {
    const apiError = error as { statusCode?: number, data?: ApiErrorBody }
    errorMessage.value = apiError.statusCode === 429
      ? 'Too many inquiries were submitted. Please try again later.'
      : apiError.data?.message === 'Invalid inquiry.'
        ? 'Please review your details and try again.'
        : 'We could not submit your inquiry. Please try again or contact us by email.'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <section class="inquiry-panel" aria-labelledby="inquiry-heading">
    <div class="inquiry-panel__intro">
      <div class="eyebrow">Project inquiry</div>
      <h2 id="inquiry-heading">Tell us what you need</h2>
      <p v-if="productName">Your inquiry will include <strong>{{ productName }}</strong>.</p>
      <p v-else>Share your application and sourcing requirements with our team.</p>
    </div>

    <form class="inquiry-form" novalidate @submit.prevent="submit">
      <div v-if="errorMessage" class="form-message form-message--error" role="alert">{{ errorMessage }}</div>
      <div v-if="referenceNumber" class="form-message form-message--success" role="status">
        Thank you. Your inquiry reference is <strong>{{ referenceNumber }}</strong>.
      </div>

      <div class="form-grid">
        <div class="field"><label for="inquiry-name">Name *</label><input id="inquiry-name" v-model="form.name" autocomplete="name" required maxlength="200"></div>
        <div class="field"><label for="inquiry-company">Company *</label><input id="inquiry-company" v-model="form.company" autocomplete="organization" required maxlength="255"></div>
        <div class="field"><label for="inquiry-country">Country *</label><input id="inquiry-country" v-model="form.country" autocomplete="country-name" required maxlength="100"></div>
        <div class="field"><label for="inquiry-email">Business Email *</label><input id="inquiry-email" v-model="form.email" type="email" autocomplete="email" required maxlength="320"></div>
        <div class="field"><label for="inquiry-phone">Phone</label><input id="inquiry-phone" v-model="form.phone" type="tel" autocomplete="tel" maxlength="100"></div>
        <div class="field"><label for="inquiry-quantity">Estimated Quantity</label><input id="inquiry-quantity" v-model="form.quantity" maxlength="100"></div>
        <div class="field field--wide"><label for="inquiry-message">Message *</label><textarea id="inquiry-message" v-model="form.message" rows="6" required maxlength="5000" placeholder="Product, application, specifications and target quantity" /></div>
      </div>
      <div class="honeypot" aria-hidden="true"><label for="inquiry-website">Website</label><input id="inquiry-website" v-model="form.website" tabindex="-1" autocomplete="off"></div>
      <p class="form-privacy">We use these details to respond to your inquiry. See our <NuxtLink to="/privacy">Privacy Policy</NuxtLink>.</p>
      <button class="button" type="submit" :disabled="submitting">{{ submitting ? 'Sending…' : 'Send inquiry' }}</button>
    </form>
  </section>
</template>
