<script setup lang="ts">
import { computed } from 'vue'
import {
  NConfigProvider,
  NDialogProvider,
  NMessageProvider,
  darkTheme,
  dateZhCN,
  zhCN,
  type GlobalThemeOverrides,
} from 'naive-ui'
import { useThemeStore } from './stores/theme'

const themeStore = useThemeStore()

const fontFamily =
  '-apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif'

const lightOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: '#11685f',
    primaryColorHover: '#1a7f74',
    primaryColorPressed: '#0b4a43',
    primaryColorSuppl: '#1a7f74',
    infoColor: '#11685f',
    infoColorHover: '#1a7f74',
    infoColorPressed: '#0b4a43',
    infoColorSuppl: '#1a7f74',
    successColor: '#0f9d76',
    warningColor: '#e08a00',
    errorColor: '#e5484d',
    bodyColor: '#f5f7f8',
    cardColor: '#ffffff',
    modalColor: '#ffffff',
    popoverColor: '#ffffff',
    tableColor: '#ffffff',
    tableHeaderColor: '#f7faf9',
    borderRadius: '8px',
    fontFamily,
  },
  Tooltip: {
    color: 'var(--tooltip-bg)',
    textColor: 'var(--tooltip-text)',
    boxShadow: '0 0 0 1px var(--tooltip-border), var(--tooltip-shadow)',
  },
}

const darkOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: '#3cc4b2',
    primaryColorHover: '#5dd6c6',
    primaryColorPressed: '#2eab9b',
    primaryColorSuppl: '#3cc4b2',
    infoColor: '#3cc4b2',
    infoColorHover: '#5dd6c6',
    infoColorPressed: '#2eab9b',
    infoColorSuppl: '#3cc4b2',
    successColor: '#39c9a0',
    successColorHover: '#55d8b4',
    successColorPressed: '#2bb28b',
    successColorSuppl: '#39c9a0',
    warningColor: '#f0a93b',
    warningColorHover: '#f4bb63',
    warningColorPressed: '#d9932c',
    warningColorSuppl: '#f0a93b',
    errorColor: '#ff6b70',
    errorColorHover: '#ff8589',
    errorColorPressed: '#e85b60',
    errorColorSuppl: '#ff6b70',
    bodyColor: '#0e1719',
    cardColor: '#152125',
    modalColor: '#152125',
    popoverColor: '#1b2a2f',
    tableColor: '#152125',
    tableHeaderColor: '#18262a',
    tableColorHover: 'rgba(60, 196, 178, 0.06)',
    tableColorStriped: 'rgba(255, 255, 255, 0.02)',
    inputColor: '#111c1f',
    inputColorDisabled: '#131f22',
    borderColor: '#24383d',
    dividerColor: '#1d2f34',
    textColorBase: '#e7efee',
    textColor1: '#e7efee',
    textColor2: '#b3c5c3',
    textColor3: '#829a99',
    textColorDisabled: '#5e7574',
    placeholderColor: '#6f8786',
    placeholderColorDisabled: '#566b6a',
    iconColor: '#829a99',
    iconColorHover: '#b3c5c3',
    iconColorPressed: '#e7efee',
    hoverColor: 'rgba(60, 196, 178, 0.1)',
    pressedColor: 'rgba(60, 196, 178, 0.16)',
    actionColor: '#18282c',
    tagColor: '#1c2c30',
    buttonColor2: '#1c2f33',
    buttonColor2Hover: '#223a3f',
    buttonColor2Pressed: '#182a2e',
    scrollbarColor: 'rgba(130, 154, 153, 0.28)',
    scrollbarColorHover: 'rgba(130, 154, 153, 0.45)',
    borderRadius: '8px',
    fontFamily,
  },
  Tooltip: {
    color: 'var(--tooltip-bg)',
    textColor: 'var(--tooltip-text)',
    boxShadow: '0 0 0 1px var(--tooltip-border), var(--tooltip-shadow)',
  },
}

const themeOverrides = computed<GlobalThemeOverrides>(() =>
  themeStore.isDark ? darkOverrides : lightOverrides,
)
</script>

<template>
  <n-config-provider
    :locale="zhCN"
    :date-locale="dateZhCN"
    :theme="themeStore.isDark ? darkTheme : null"
    :theme-overrides="themeOverrides"
  >
    <n-message-provider>
      <n-dialog-provider>
        <router-view />
      </n-dialog-provider>
    </n-message-provider>
  </n-config-provider>
</template>
