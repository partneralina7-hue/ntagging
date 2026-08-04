<script setup lang="ts">
import InquiryForm from '../components/inquiry/InquiryForm.vue'

const { email, emailUrl, whatsappUrl } = useContact()
usePageSeo({ title: 'Contact | ntagging', description: 'Send a B2B product inquiry to ntagging by form, email or WhatsApp.', path: '/contact' })
</script>

<template>
  <div>
    <section class="page-hero page-hero--compact"><div class="container"><div class="eyebrow">Contact ntagging</div><h1>Start a product sourcing conversation</h1><p>Share the product, application, specifications and estimated quantity you are considering.</p></div></section>
    <section class="section contact-section"><div class="container contact-grid">
      <aside class="contact-card"><div class="eyebrow">Direct contact</div><h2>Choose the channel that works for you</h2><p>For product-specific questions, include the product name or SKU so the conversation has the right context.</p><a class="contact-method" :href="emailUrl"><span>Email</span><strong>{{ email }}</strong></a><a class="contact-method" :href="whatsappUrl" target="_blank" rel="noopener noreferrer"><span>WhatsApp</span><strong>Open a conversation</strong></a><p class="contact-card__note">The inquiry form provides a public reference number after a successful submission.</p></aside>
      <InquiryForm />
    </div></section>
  </div>
</template>
