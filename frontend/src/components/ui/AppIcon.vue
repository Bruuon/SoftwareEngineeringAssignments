<template>
  <svg
    :width="size"
    :height="size"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.75"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
    focusable="false"
    class="app-icon"
  >
    <path :d="paths[name]" />
  </svg>
</template>

<script setup>
defineProps({
  name: { type: String, required: true },
  size: { type: [Number, String], default: 20 },
})

const paths = {
  sparkle: 'M12 2l2.4 7.6L22 12l-7.6 2.4L12 22l-2.4-7.6L2 12l7.6-2.4Z',
  expand: 'M14 4h6v6m0-6-7 7M4 14v6h6m-6 0 7-7',
  cloche: 'M3 16.5h18M4.5 14a7.5 7.5 0 0 1 15 0M11 4.5h2M12 4.5v2M5 20h14',
  store: 'M3 10l2-6h14l2 6M3 10a3 3 0 0 0 6 0 3 3 0 0 0 6 0 3 3 0 0 0 6 0M5 13v7h14v-7M9 20v-5h5v5',
  bag: 'M5 7.5h14l1 13H4l1-13ZM9 9V6a3 3 0 0 1 6 0v3',
  orders: 'M5.5 3.5l2 1 2-1 2.5 1 2.5-1 2 1 2-1v17l-2-1-2 1-2.5-1-2.5 1-2-1-2 1v-17ZM9 9h6M9 13h6',
  wallet:
    'M19 8V5a1 1 0 0 0-1-1L5 6a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V9a1 1 0 0 0-1-1H6M21 12h-5a2 2 0 0 0 0 4h5M16.5 14h.1',
  ticket: 'M3 6h18v4a2 2 0 0 0 0 4v4H3v-4a2 2 0 0 0 0-4V6ZM15 6v2m0 3v2m0 3v2',
  'map-pin':
    'M19 10c0 5-7 11-7 11S5 15 5 10a7 7 0 1 1 14 0ZM14.5 10a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0Z',
  locate: 'M12 2v3m0 14v3M2 12h3m14 0h3M19 12a7 7 0 1 1-14 0 7 7 0 0 1 14 0Zm-5 0a2 2 0 1 1-4 0 2 2 0 0 1 4 0Z',
  user: 'M15.5 7.5a3.5 3.5 0 1 1-7 0 3.5 3.5 0 0 1 7 0ZM4.5 20a7.5 7.5 0 0 1 15 0',
  logout: 'M10 4H5v16h5M9 12h12m-4-4 4 4-4 4',
  grid: 'M3.5 3.5h6v6h-6zM14.5 3.5h6v6h-6zM3.5 14.5h6v6h-6zM14.5 14.5h6v6h-6z',
  utensils: 'M5 3v6a3 3 0 0 0 6 0V3M8 3v18M19 21V3c-3 2-5 6-5 10h5',
  package: 'M12 3l9 5-9 5-9-5 9-5ZM3 8v9l9 5 9-5V8M12 13v9M8 5l9 5',
  receipt: 'M5 3h14v18l-3-2-4 2-4-2-3 2V3ZM8 7h8M8 11h8M8 15h4',
  shield: 'M12 3l8 3v5c0 5-4.5 8-8 10-3.5-2-8-5-8-10V6l8-3ZM8.5 11.5l2.5 2.5 4.5-5',
  sliders:
    'M3 7h6m4 0h8M3 17h10m4 0h4M13 7a2 2 0 1 1-4 0 2 2 0 0 1 4 0ZM17 17a2 2 0 1 1-4 0 2 2 0 0 1 4 0Z',
  star: 'M12 3l2.7 5.5 6.1.9-4.4 4.3 1.1 6.1-5.5-2.9-5.5 2.9 1.1-6.1-4.4-4.3 6.1-.9L12 3Z',
  'arrow-right': 'M4 12h15m-6-6 6 6-6 6',
  'arrow-left': 'M20 12H5m6-6-6 6 6 6',
  plus: 'M5 12h14M12 5v14',
  minus: 'M5 12h14',
  check: 'm5 12 4.5 4.5L19 7',
  copy: 'M9 8h11v13H9zM6 17H4V3h12v2',
  eye: 'M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12ZM15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z',
  'eye-off':
    'm3 3 18 18M9 5.5a12 12 0 0 1 3-.5c6.5 0 10 7 10 7a16 16 0 0 1-3.1 3.9M15.2 18.4a10 10 0 0 1-3.2.6c-6.5 0-10-7-10-7a18 18 0 0 1 3.8-4.6M9.9 9.9a3 3 0 0 0 4.2 4.2',
  trash: 'M3 6h18M9 6V3h6v3M5.5 6l1 15h11l1-15M10 10v7m4-7v7',
  truck:
    'M2 5h12v12H9m-5 0H2V5Zm12 4h4l4 5v3h-3m-3 0h-2M8.5 18a2 2 0 1 1-4 0 2 2 0 0 1 4 0ZM19.5 18a2 2 0 1 1-4 0 2 2 0 0 1 4 0Z',
  loader: 'M20.5 12a8.5 8.5 0 1 1-8.5-8.5',
  search: 'M17 10a7 7 0 1 1-14 0 7 7 0 0 1 14 0Zm-2 5 6 6',
  close: 'M6 6l12 12M18 6 6 18',
  lock: 'M7 11V7a5 5 0 0 1 10 0v4M5 11h14v9a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-9Z',
  chip: 'M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2ZM9 4v5H4m16 0h-5V4M4 15h5v5m6 0v-5h5M9 9h6v6H9z',
  chart: 'M4 19h16M7 15v-4M12 15V7M17 15v-6',
}
</script>

<style scoped>
.app-icon {
  display: inline-block;
  flex: none;
  vertical-align: middle;
}
</style>
