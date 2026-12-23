<script setup lang="ts">
import type { LocationQueryRaw } from 'vue-router'

defineProps<{
  group: {name:string; tabs?:{name:string; path:string}[]}
  query?: LocationQueryRaw
}>()
</script>

<template>
  <nav :aria-label="group.name">
    <RouterLink v-for="tab in group.tabs" :key="tab.path" :to="{path:tab.path, query}">{{tab.name}}</RouterLink>
  </nav>
</template>

<style scoped>
nav { display:flex; gap:clamp(16px,4vw,32px); margin:-10px 0 20px; border-bottom:1px solid var(--line); }
a { display:flex; align-items:center; min-height:44px; color:var(--muted); border-bottom:3px solid transparent; }
a:hover, a.router-link-exact-active { color:var(--accent); }
a.router-link-exact-active { border-color:currentColor; font-weight:600; }
@media (max-width: 480px) {
  nav { justify-content:space-around; gap:4px; margin-bottom:14px; font-size:14px; }
}
</style>
