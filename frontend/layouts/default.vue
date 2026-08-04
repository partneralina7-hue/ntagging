<script setup lang="ts">
import SiteFooter from '../components/site/SiteFooter.vue'
import SiteHeader from '../components/site/SiteHeader.vue'
import CookieNotice from '../components/site/CookieNotice.vue'
</script>

<template>
  <div class="site-shell">
    <a class="skip-link" href="#main-content">Skip to main content</a>
    <SiteHeader />
    <main id="main-content" tabindex="-1">
      <slot />
    </main>
    <SiteFooter />
    <CookieNotice />
  </div>
</template>
