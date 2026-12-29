<script setup lang="ts">
const paths = {
  link: 'M10 13a5 5 0 0 0 7.5.5l3-3a5 5 0 0 0-7-7l-1.8 1.8 M14 11a5 5 0 0 0-7.5-.5l-3 3a5 5 0 0 0 7 7l1.8-1.8',
  user: 'M16 7a4 4 0 1 1-8 0 4 4 0 1 1 8 0 M4 21v-2a5 5 0 0 1 5-5h6a5 5 0 0 1 5 5v2',
  lock: 'M5 10h14a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1 M7 10V7a5 5 0 0 1 10 0v3 M12 14v3',
  eye: 'M2 12Q12-4 22 12Q12 28 2 12Z M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0',
  hidden: 'M3 3l18 18M9 5.5Q16 3 22 12l-3 4M6 7l-4 5q6 10 15 6M10 10a3 3 0 0 0 4 4',
  logout: 'M10 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h5 M10 12h11m-5-5 5 5-5 5',
  arrow: 'M4 12h16m-6-6 6 6-6 6',
  'arrow-up-right': 'M7 17 17 7 M7 7h10v10',
  calendar: 'M5 5h14q2 0 2 2v12q0 2-2 2H5q-2 0-2-2V7q0-2 2-2M3 10h18M8 3v4m8-4v4',
  copy: 'M11 9h8q2 0 2 2v8q0 2-2 2h-8q-2 0-2-2v-8q0-2 2-2 M15 5q0-2-2-2H5q-2 0-2 2v8q0 2 2 2',
  edit: 'M4 16 15 5a2.8 2.8 0 0 1 4 4L8 20H4v-4Zm9-9 4 4',
  search: 'M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0 M15 15l6 6',
  refresh: 'M21 4v6h-6 M3 20v-6h6 M4 8a9 9 0 0 1 16-1l1 3 M20 16a9 9 0 0 1-16 1l-1-3',
  check: 'M4 12l5 5L20 6',
  close: 'M6 6l12 12M6 18 18 6',
  down: 'M6 9l6 6 6-6',
  'chevron-right': 'M9 6l6 6-6 6',
  globe: 'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0 M2 12h20 M12 2q-9 10 0 20 9-10 0-20',
  analytics: 'M4 20V11 M10 20V5 M16 20v-7 M22 20V3 M2 20h20',
  external: 'M14 4h6v6 M20 4l-9 9 M18 13v5a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h5',
  clock: 'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0 M12 7v5l3 2',
  trash: 'M4 7h16 M9 7V4h6v3 M6 7l1 13h10l1-13 M10 11v5 M14 11v5',
  power: 'M12 3v9 M6.3 6.3a8 8 0 1 0 11.4 0',
  alert: 'M12 3 2.5 20h19L12 3Z M12 9v5 M12 17.5v.2',
  inbox: 'M4 5h16l2 9v5H2v-5l2-9Z M2 14h5l2 3h6l2-3h5',
  folder: 'M3 7a2 2 0 0 1 2-2h5l2 3h7a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7Z',
  up: 'M6 15l6-6 6 6',
  restore: 'M4 10a8 8 0 1 1 1.8 8.3 M4 4v6h6 M12 8v4l3 2',
  list: 'M8 6h13M8 12h13M8 18h13 M3.5 6h.2M3.5 12h.2M3.5 18h.2',
  sliders: 'M4 7h10M18 7h2 M4 17h2M10 17h10 M14 4v6 M8 14v6',
}

withDefaults(defineProps<{ name: keyof typeof paths; size?: number }>(), { size: 20 })
</script>

<template>
  <svg :width="size" :height="size" viewBox="0 0 24 24" fill="none" stroke="currentColor"
    stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <path :d="paths[name]" />
  </svg>
</template>
