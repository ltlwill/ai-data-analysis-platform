<script setup lang="ts">
withDefaults(
  defineProps<{
    title: string
    hint?: string
    height?: number
  }>(),
  {
    hint: '',
    height: 280,
  },
)
</script>

<template>
  <section class="panel">
    <header class="panel-head">
      <div class="panel-head-text">
        <h2>{{ title }}</h2>
        <p v-if="hint">{{ hint }}</p>
      </div>
      <div v-if="$slots.extra" class="panel-head-extra">
        <slot name="extra" />
      </div>
    </header>
    <div class="panel-body" :style="{ height: height + 'px' }">
      <slot>
        <div class="panel-empty">等待数据接入</div>
      </slot>
    </div>
  </section>
</template>

<style scoped>
.panel-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px 12px;
}

.panel-head-text {
  min-width: 0;
}

.panel-head-extra {
  flex: none;
  margin-left: auto;
}
</style>
