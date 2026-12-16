import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'

export type ThemeMode = 'light' | 'dark' | 'system'
export type ResolvedTheme = 'light' | 'dark'

export const THEME_STORAGE_KEY = 'xh_bi_app_theme'

function readStoredMode(): ThemeMode {
  const stored = localStorage.getItem(THEME_STORAGE_KEY)
  if (stored === 'light' || stored === 'dark' || stored === 'system') return stored
  return 'system'
}

export const useThemeStore = defineStore('theme', () => {
  const media = window.matchMedia('(prefers-color-scheme: dark)')
  const systemDark = ref(media.matches)
  const mode = ref<ThemeMode>(readStoredMode())

  const resolved = computed<ResolvedTheme>(() =>
    mode.value === 'system' ? (systemDark.value ? 'dark' : 'light') : mode.value,
  )
  const isDark = computed(() => resolved.value === 'dark')

  function applyTheme() {
    const root = document.documentElement
    const dark = resolved.value === 'dark'
    root.dataset.theme = resolved.value
    root.style.colorScheme = resolved.value
    root.style.backgroundColor = dark ? '#0e1719' : '#f5f7f8'
  }

  function setMode(next: ThemeMode) {
    mode.value = next
    localStorage.setItem(THEME_STORAGE_KEY, next)
  }

  media.addEventListener('change', (event) => {
    systemDark.value = event.matches
  })

  // flush: 'sync' 保证切换后 DOM 立即更新，避免组件与 CSS token 出现一帧错位
  watch(resolved, applyTheme, { immediate: true, flush: 'sync' })

  return { mode, resolved, isDark, setMode }
})
