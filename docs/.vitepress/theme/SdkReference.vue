<script setup lang="ts">
import { useData, withBase } from 'vitepress'

defineProps<{ href: string }>()
const { theme } = useData()
</script>

<template>
  <a v-if="theme.hasReference" :href="withBase(href)" target="_blank" rel="noopener"><slot /></a>
  <slot v-else />
</template>
