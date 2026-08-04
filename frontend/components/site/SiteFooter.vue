<script setup lang="ts">
const { email, emailUrl, whatsappUrl } = useContact()
</script>

<template>
  <footer class="site-footer">
    <div class="container site-footer__grid">
      <div>
        <img class="site-footer__logo" src="/images/ntagging-logo.png" alt="ntagging" width="238" height="64">
        <p>Electronic tags, RFID products and wristbands for international B2B sourcing conversations.</p>
      </div>
      <nav aria-label="Footer navigation">
        <h2>Explore</h2>
        <NuxtLink to="/products">Products</NuxtLink>
        <NuxtLink to="/about">About Us</NuxtLink>
        <NuxtLink to="/contact">Contact</NuxtLink>
        <NuxtLink to="/privacy">Privacy</NuxtLink>
        <NuxtLink to="/cookies">Cookies</NuxtLink>
        <NuxtLink to="/terms">Terms</NuxtLink>
      </nav>
      <div>
        <h2>Start a conversation</h2>
        <a :href="emailUrl">{{ email }}</a>
        <a :href="whatsappUrl" target="_blank" rel="noopener noreferrer">WhatsApp</a>
      </div>
    </div>
    <div class="container site-footer__bottom">
      <span>© {{ new Date().getFullYear() }} ntagging</span>
      <span>B2B product inquiry website</span>
    </div>
  </footer>
</template>
