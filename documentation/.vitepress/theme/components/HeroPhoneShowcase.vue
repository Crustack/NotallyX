<script setup lang="ts">
import { withBase } from 'vitepress';
</script>

<template>
  <div class="hero-phone-showcase">
    <div class="hero-phone-item">
      <img
        :src="withBase('/generated/screenshots/android/Hero_01_GridOverviewLight.png')"
        alt="NotallyX Notes Grid Overview (Light)"
        class="hero-phone-img screenshot-light"
      />
      <img
        :src="withBase('/generated/screenshots/android/Hero_01_GridOverviewDark.png')"
        alt="NotallyX Notes Grid Overview (Dark)"
        class="hero-phone-img screenshot-dark"
      />
    </div>
    <div class="hero-phone-item">
      <img
        :src="withBase('/generated/screenshots/android/Hero_02_RichTextLight.png')"
        alt="NotallyX Rich Text Note Editor (Light)"
        class="hero-phone-img screenshot-light"
      />
      <img
        :src="withBase('/generated/screenshots/android/Hero_02_RichTextDark.png')"
        alt="NotallyX Rich Text Note Editor (Dark)"
        class="hero-phone-img screenshot-dark"
      />
    </div>
  </div>
</template>

<style scoped>
.hero-phone-showcase {
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: center;
  gap: 1.25rem;
  width: 100%;
  max-width: 620px;
}

.hero-phone-item {
  flex: 1 1 0;
  max-width: 285px;
  transition: transform 0.25s ease;
}

.hero-phone-item:hover {
  transform: translateY(-4px);
}

.hero-phone-img {
  display: block;
  width: 100%;
  height: auto;
  filter: drop-shadow(0 16px 28px rgba(0, 0, 0, 0.22));
}

.dark .hero-phone-img {
  filter: drop-shadow(0 18px 34px rgba(0, 0, 0, 0.65));
}

@media (max-width: 639px) {
  .hero-phone-showcase {
    gap: 0.75rem;
    max-width: 100%;
  }
}
</style>
