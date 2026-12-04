<script setup lang="ts">
defineProps<{ name: string }>()
</script>

<template>
  <svg
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.7"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <template v-if="name === 'Utensils'">
      <path d="M5 3v5a3 3 0 0 0 3 3v10" />
      <path d="M11 3v5a3 3 0 0 1-3 3" />
      <path d="M16.5 3c1.7 1.8 2.5 4 2.5 6.3 0 1.6-1 2.7-2.5 3V21" />
      <path d="M16.5 3c-1.6 0-2.5 1.1-2.5 2.5S14.9 8 16.5 8" />
    </template>
    <template v-else-if="name === 'ShoppingBag'">
      <path d="M5 8h14l-1.1 12H6.1L5 8Z" />
      <path d="M9 8V6a3 3 0 0 1 6 0v2" />
    </template>
    <template v-else-if="name === 'Bus'">
      <path d="M6 17V6a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v11" />
      <path d="M4 17h16v-4H4v4Z" />
      <circle cx="7.5" cy="19" r="1.4" />
      <circle cx="16.5" cy="19" r="1.4" />
      <path d="M7 8h10M7 12h10" />
    </template>
    <template v-else-if="name === 'BookOpen'">
      <path d="M12 6.5C10.4 5 8 4.5 4.5 5v13c3.5-.5 5.9 0 7.5 1.5 1.6-1.5 4-2 7.5-1.5V5C16 4.5 13.6 5 12 6.5Z" />
      <path d="M12 6.5v13" />
    </template>
    <template v-else-if="name === 'Gamepad2'">
      <path d="M7 8h10a4 4 0 0 1 3.7 5.5l-1.2 3a2.5 2.5 0 0 1-4.3.6L14 15h-4l-1.2 2.1a2.5 2.5 0 0 1-4.3-.6l-1.2-3A4 4 0 0 1 7 8Z" />
      <path d="M8 11v3M6.5 12.5h3" />
      <path d="M15.8 11.6h.01M17.6 13.4h.01" />
    </template>
    <template v-else-if="name === 'Shirt'">
      <path d="M8 3 4 6l2.5 3.5L8 8.5V21h8V8.5l1.5 1L20 6l-4-3-2 2h-4L8 3Z" />
    </template>
    <template v-else-if="name === 'Users'">
      <circle cx="12" cy="9" r="3" />
      <path d="M16 20a4 4 0 0 0-8 0" />
      <path d="M20 20a3.5 3.5 0 0 0-2.5-3.4M17 6.5a2.7 2.7 0 0 1 0 5" />
      <path d="M4 20a3.5 3.5 0 0 1 2.5-3.4M7 6.5a2.7 2.7 0 0 0 0 5" />
    </template>
    <template v-else-if="name === 'HeartPulse'">
      <path d="M20.8 5.6a5 5 0 0 0-7.1 0L12 7.3l-1.7-1.7a5 5 0 1 0-7.1 7.1L12 21l2.4-2.4" />
      <path d="M3.5 12h4l2-4 3 8 2-4h6" />
    </template>
    <template v-else>
      <circle cx="12" cy="12" r="8" />
      <path d="M8.5 12h7M12 8.5v7" />
    </template>
  </svg>
</template>
