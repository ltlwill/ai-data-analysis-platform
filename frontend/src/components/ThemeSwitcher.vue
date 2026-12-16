<script setup lang="ts">
import { computed, h, type Component } from 'vue'
import { NButton, NDropdown, NIcon, type DropdownOption } from 'naive-ui'
import { CheckmarkOutline, DesktopOutline, MoonOutline, SunnyOutline } from '@vicons/ionicons5'
import { useThemeStore, type ThemeMode } from '../stores/theme'

withDefaults(defineProps<{ compact?: boolean }>(), { compact: false })

const theme = useThemeStore()

const modeMeta: Record<ThemeMode, { label: string; icon: Component }> = {
  light: { label: '浅色', icon: SunnyOutline },
  dark: { label: '深色', icon: MoonOutline },
  system: { label: '跟随系统', icon: DesktopOutline },
}

const modeLabel = computed(() => modeMeta[theme.mode].label)
const modeIcon = computed(() => modeMeta[theme.mode].icon)

const options = computed<DropdownOption[]>(() =>
  (['light', 'dark', 'system'] as ThemeMode[]).map((mode) => {
    const meta = modeMeta[mode]
    const selected = theme.mode === mode
    return {
      key: mode,
      label: () =>
        h(
          'span',
          {
            style:
              'display: inline-flex; align-items: center; gap: 8px; min-width: 108px; width: 100%;',
          },
          [
            h(NIcon, { size: 15 }, { default: () => h(meta.icon) }),
            h('span', { style: 'flex: 1;' }, meta.label),
            selected
              ? h(
                  NIcon,
                  { size: 14, style: 'color: var(--accent);' },
                  { default: () => h(CheckmarkOutline) },
                )
              : null,
          ],
        ),
      icon: undefined,
    }
  }),
)

function onSelect(key: string | number) {
  theme.setMode(key as ThemeMode)
}
</script>

<template>
  <n-dropdown
    trigger="click"
    placement="bottom-end"
    :options="options"
    :show-arrow="true"
    @select="onSelect"
  >
    <n-button
      quaternary
      size="small"
      class="theme-trigger"
      :aria-label="`切换主题，当前${modeLabel}`"
      :title="`切换主题（当前：${modeLabel}）`"
    >
      <template #icon>
        <n-icon :size="16">
          <component :is="modeIcon" />
        </n-icon>
      </template>
      <span v-if="!compact" class="theme-trigger-label">{{ modeLabel }}</span>
    </n-button>
  </n-dropdown>
</template>

<style scoped>
.theme-trigger-label {
  white-space: nowrap;
}

@media (max-width: 720px) {
  .theme-trigger-label {
    display: none;
  }
}
</style>
