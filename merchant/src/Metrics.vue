<script setup lang="ts">
defineProps<{ values: [string, string | number][] }>();
</script>
<template>
  <div class="metrics">
    <div v-for="[name, value] in values" :key="name">
      <small>{{ name }}</small><strong>{{ value }}</strong>
    </div>
  </div>
</template>
