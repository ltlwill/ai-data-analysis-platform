<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { NButton, NIcon, NSpace, NSpin } from 'naive-ui'
import { OpenOutline, RefreshOutline } from '@vicons/ionicons5'
import { findExternalLeafById } from '../config/menu'
import { useMenuStore } from '../stores/menu'
import { isHttpExternalUrl, openExternalInNewTab } from '../utils/externalLink'

const SLOW_LOAD_MS = 15000

const props = defineProps<{ menuId: number }>()
const menuStore = useMenuStore()

const reloadToken = ref(0)
const iframeReady = ref(false)
const frameSlow = ref(false)
let slowTimer: number | null = null

const leaf = computed(() => findExternalLeafById(menuStore.visibleTree, props.menuId))
const externalUrl = computed(() => {
  const url = leaf.value?.externalUrl
  return isHttpExternalUrl(url) ? url : ''
})
const title = computed(() => leaf.value?.title || '外部看板')
const isIframe = computed(() => (leaf.value?.openMode === 'new_tab' ? 'new_tab' : 'iframe') === 'iframe')
const active = computed(() => Boolean(leaf.value && externalUrl.value && isIframe.value))
const frameKey = computed(() => `${props.menuId}:${reloadToken.value}`)

function clearSlowTimer() {
  if (slowTimer !== null) {
    window.clearTimeout(slowTimer)
    slowTimer = null
  }
}

function startLoading() {
  clearSlowTimer()
  iframeReady.value = false
  frameSlow.value = false
  if (!active.value) return
  slowTimer = window.setTimeout(() => {
    frameSlow.value = true
    slowTimer = null
  }, SLOW_LOAD_MS)
}

watch([frameKey, externalUrl, active], startLoading, { immediate: true })

onBeforeUnmount(clearSlowTimer)

function onFrameLoad() {
  clearSlowTimer()
  frameSlow.value = false
  iframeReady.value = true
}

function reloadFrame() {
  reloadToken.value += 1
}

function openInNewTab() {
  if (!externalUrl.value) return
  openExternalInNewTab(externalUrl.value)
}
</script>

<template>
  <div class="external-view">
    <template v-if="active">
      <div class="external-stage">
        <iframe
          :key="frameKey"
          class="external-frame"
          :src="externalUrl"
          :title="`${title} - 外部看板`"
          referrerpolicy="strict-origin-when-cross-origin"
          allow="clipboard-read; clipboard-write; fullscreen"
          allowfullscreen
          @load="onFrameLoad"
        />
        <div v-if="!iframeReady" class="external-overlay">
          <template v-if="!frameSlow">
            <n-spin size="small" />
            <span>正在加载外部看板…</span>
          </template>
          <template v-else>
            <div class="external-overlay-title">外部看板加载时间较长</div>
            <div class="external-overlay-desc">
              可能是网络较慢，或对方看板限制了 iframe 内嵌。可继续等待，或在新窗口打开、重新加载。
            </div>
            <n-space justify="center" :size="8">
              <n-button size="small" type="primary" @click="openInNewTab">
                <template #icon>
                  <n-icon><OpenOutline /></n-icon>
                </template>
                新窗口打开
              </n-button>
              <n-button size="small" @click="reloadFrame">
                <template #icon>
                  <n-icon><RefreshOutline /></n-icon>
                </template>
                重新加载
              </n-button>
            </n-space>
          </template>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.external-view {
  display: flex;
  flex-direction: column;
  height: calc(100vh - var(--topbar-height));
  min-height: 360px;
  background: var(--bg);
}

.external-stage {
  position: relative;
  flex: 1 1 auto;
  min-height: 0;
  background: var(--card);
}

.external-frame {
  display: block;
  width: 100%;
  height: 100%;
  border: 0;
  background: #fff;
}

.external-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 24px;
  font-size: 13px;
  color: var(--muted);
  text-align: center;
  background: var(--bg);
}

.external-overlay-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text);
}

.external-overlay-desc {
  max-width: 440px;
  line-height: 1.7;
}
</style>
