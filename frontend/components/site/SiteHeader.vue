<script setup lang="ts">
const menuOpen = ref(false)

function closeMenu() {
  menuOpen.value = false
}
</script>

<template>
  <header class="site-header">
    <div class="container site-header__inner">
      <NuxtLink class="brand-link" to="/" aria-label="ntagging home" @click="closeMenu">
        <img src="/images/ntagging-logo.png" alt="ntagging" width="238" height="64">
      </NuxtLink>

      <button
        class="nav-toggle"
        type="button"
        aria-controls="primary-navigation"
        :aria-expanded="menuOpen"
        aria-label="Toggle navigation"
        @click="menuOpen = !menuOpen"
      >
        <span aria-hidden="true" />
        <span aria-hidden="true" />
        <span aria-hidden="true" />
      </button>

      <nav id="primary-navigation" class="primary-nav" :class="{ 'primary-nav--open': menuOpen }" aria-label="Primary navigation">
        <NuxtLink to="/" @click="closeMenu">Home</NuxtLink>
        <NuxtLink to="/products" @click="closeMenu">Products</NuxtLink>
        <NuxtLink to="/about" @click="closeMenu">About Us</NuxtLink>
        <NuxtLink to="/contact" @click="closeMenu">Contact</NuxtLink>
        <NuxtLink class="button button--small" to="/contact" @click="closeMenu">Get a Quote</NuxtLink>
      </nav>
    </div>
  </header>
</template>
