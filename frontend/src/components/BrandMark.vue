<script setup lang="ts">
withDefaults(defineProps<{ size?: number }>(), { size: 34 })
</script>

<template>
  <svg :width="size" :height="size" viewBox="0 0 40 40" fill="none" aria-hidden="true">
    <rect width="40" height="40" rx="11" fill="#C74A1D" />
    <path d="M9 13.5h16.5M20.5 8.5l5 5-5 5M9 26h8" stroke="#102B26" stroke-width="3.2"
      stroke-linecap="round" stroke-linejoin="round" />
    <circle cx="27" cy="26" r="2.5" fill="#102B26" />
  </svg>
</template>
