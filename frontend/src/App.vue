<template>
  <div class="page-shell">
    <Navbar v-if="showNavbar" />
    <main class="page-main" :class="{ 'auth-full-main': !showNavbar }">
      <router-view />
    </main>
    <footer v-if="showNavbar" class="page-footer">
      校园活动发现与个人计划平台
    </footer>
  </div>
</template>

<script setup>
import { computed } from 'vue';
import { useRoute } from 'vue-router';
import Navbar from './components/Navbar.vue';
import { authStore } from './stores/auth.js';

const route = useRoute();
const showNavbar = computed(() => Boolean(authStore.user) && route.name !== 'auth');
</script>

<style scoped>
.auth-full-main {
  max-width: none;
  padding: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}
</style>
