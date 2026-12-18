<script setup lang="ts">
import { NIcon, NTooltip } from 'naive-ui'
import { HelpCircleOutline } from '@vicons/ionicons5'

type KpiTrend = {
  label: string
  value: string
  hint?: string
  direction?: 'up' | 'down' | 'flat'
  tooltip?: string
}

withDefaults(
  defineProps<{
    label: string
    value: string
    foot?: string
    footWrap?: boolean
    tone?: 'default' | 'ok' | 'bad' | 'warn' | 'info' | 'violet' | 'blue'
    trends?: KpiTrend[]
    trendsInline?: boolean
    description?: string
  }>(),
  {
    foot: '',
    footWrap: false,
    tone: 'default',
    trends: () => [],
    trendsInline: false,
    description: '',
  },
)
</script>

<template>
  <div class="kpi-card">
    <div class="kpi-head">
      <div class="kpi-label">{{ label }}</div>
      <n-tooltip
        v-if="description"
        :trigger="'hover'"
        placement="top-end"
        :content-style="{ maxWidth: '300px', lineHeight: '1.6' }"
      >
        <template #trigger>
          <span class="kpi-help" tabindex="0" role="img" :aria-label="`${label}统计口径说明`">
            <n-icon :size="14"><HelpCircleOutline /></n-icon>
          </span>
        </template>
        <div class="kpi-help-title">{{ label }}统计口径</div>
        <div class="kpi-help-desc">{{ description }}</div>
      </n-tooltip>
    </div>
    <div class="kpi-value" :class="tone">{{ value }}</div>
    <div v-if="trends.length" class="kpi-trends" :class="{ inline: trendsInline }">
      <n-tooltip
        v-for="trend in trends"
        :key="trend.label"
        trigger="hover"
        :disabled="!trend.tooltip"
      >
        <template #trigger>
          <div class="kpi-trend">
            <span class="kpi-trend-label">{{ trend.label }}</span>
            <span class="kpi-trend-value" :class="trend.direction || 'flat'">
              {{ trend.value }}
            </span>
            <span v-if="trend.hint" class="kpi-trend-hint">{{ trend.hint }}</span>
          </div>
        </template>
        {{ trend.tooltip }}
      </n-tooltip>
    </div>
    <div class="kpi-foot" :class="{ wrap: footWrap }">{{ foot || '&nbsp;' }}</div>
  </div>
</template>

<style scoped>
.kpi-card {
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 12px;
  box-shadow: var(--shadow);
  padding: 16px 18px;
  min-width: 0;
  transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease;
}

.kpi-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-hover);
  border-color: var(--accent-border);
}

@media (prefers-reduced-motion: reduce) {
  .kpi-card {
    transition: none;
  }

  .kpi-card:hover {
    transform: none;
  }
}

.kpi-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-height: 18px;
}

.kpi-label {
  font-size: 12px;
  color: var(--muted);
  display: flex;
  align-items: center;
  gap: 6px;
  line-height: 18px;
}

.kpi-help {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  color: var(--muted);
  cursor: help;
  transition: color 0.18s ease, background-color 0.18s ease;
}

.kpi-help:hover,
.kpi-help:focus-visible {
  color: var(--accent);
  background: var(--accent-soft);
  outline: none;
}

.kpi-help-title {
  font-weight: 600;
  color: var(--tooltip-title);
  margin-bottom: 2px;
}

.kpi-help-desc {
  color: var(--tooltip-text);
}

.kpi-value {
  font-size: 26px;
  font-weight: 650;
  letter-spacing: 0.3px;
  margin-top: 6px;
  font-variant-numeric: tabular-nums;
}

.kpi-value.ok {
  color: var(--ok);
}

.kpi-value.bad {
  color: var(--bad);
}

.kpi-value.warn {
  color: var(--warn);
}

.kpi-value.info {
  color: var(--accent);
}

.kpi-value.violet {
  color: var(--violet);
}

.kpi-value.blue {
  color: var(--blue);
}

.kpi-trends {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin-top: 6px;
  min-width: 0;
}

.kpi-trends.inline {
  flex-direction: row;
  align-items: center;
  gap: 14px;
}

.kpi-trend {
  display: flex;
  align-items: baseline;
  gap: 6px;
  min-width: 0;
  font-size: 12px;
  line-height: 1.5;
  white-space: nowrap;
}

.kpi-trend-label {
  flex: none;
  color: var(--muted);
}

.kpi-trend-value {
  flex: none;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.kpi-trend-value.up {
  color: var(--bad);
}

.kpi-trend-value.down {
  color: var(--ok);
}

.kpi-trend-value.flat {
  color: var(--muted);
}

.kpi-trend-hint {
  min-width: 0;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
}

.kpi-foot {
  font-size: 12px;
  color: var(--muted);
  margin-top: 4px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.kpi-foot.wrap {
  white-space: normal;
  overflow: visible;
  text-overflow: clip;
  line-height: 1.45;
}
</style>
