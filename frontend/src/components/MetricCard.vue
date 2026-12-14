<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{
  label: string
  value: string | number
  detail?: string
  accent?: 'terracotta' | 'sage' | 'slate' | 'ochre' | 'indigo' | 'rose' | 'mint' | 'amber' | 'dark'
}>()

const resolvedTone = computed(() => {
  switch (props.accent) {
    case 'slate':
    case 'rose':
      return 'rose'
    case 'sage':
    case 'mint':
      return 'mint'
    case 'ochre':
    case 'amber':
      return 'amber'
    case 'dark':
      return 'dark'
    default:
      return 'indigo'
  }
})
</script>

<template>
  <a-card
    class="metric-card"
    :class="[`metric-card--${accent || 'terracotta'}`, `metric-card--tone-${resolvedTone}`]"
    :bordered="false"
  >
    <div class="metric-card__top">
      <span class="metric-card__label">{{ label }}</span>
      <span class="metric-card__icon" aria-hidden="true">
        <svg
          v-if="resolvedTone === 'rose'"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <path d="M21 15a4 4 0 0 1-4 4H8l-5 3V7a4 4 0 0 1 4-4h10a4 4 0 0 1 4 4z" />
        </svg>
        <svg
          v-else-if="resolvedTone === 'mint'"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <path d="M12 3l7 3v5c0 4.5-3 8.2-7 10-4-1.8-7-5.5-7-10V6l7-3z" />
          <path d="M9 12l2 2 4-4" />
        </svg>
        <svg
          v-else-if="resolvedTone === 'amber'"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <path d="M13 2 4.5 13.5H11L9.5 22 19 10h-6.5L13 2z" />
        </svg>
        <svg
          v-else
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <rect x="3" y="3" width="8" height="8" rx="2.5" />
          <rect x="13" y="3" width="8" height="5" rx="2" />
          <rect x="13" y="10" width="8" height="11" rx="2.5" />
          <rect x="3" y="13" width="8" height="8" rx="2.5" />
        </svg>
      </span>
    </div>
    <strong>{{ value }}</strong>
    <small v-if="detail">{{ detail }}</small>
  </a-card>
</template>
