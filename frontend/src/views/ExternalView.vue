<script setup lang="ts">
import { computed } from 'vue'
import { NButton, NIcon, NResult, NSpace } from 'naive-ui'
import { HomeOutline, OpenOutline } from '@vicons/ionicons5'
import { useRoute, useRouter } from 'vue-router'
import { findExternalLeafById } from '../config/menu'
import { useMenuStore } from '../stores/menu'
import { isHttpExternalUrl, openExternalInNewTab } from '../utils/externalLink'

const route = useRoute()
const router = useRouter()
const menuStore = useMenuStore()

const menuId = computed<number | null>(() => {
  const raw = Array.isArray(route.params.menuId) ? route.params.menuId[0] : route.params.menuId
  const parsed = Number(raw)
  return Number.isInteger(parsed) && parsed > 0 ? parsed : null
})

const leaf = computed(() => {
  if (menuId.value == null) return null
  return findExternalLeafById(menuStore.visibleTree, menuId.value)
})

const externalUrl = computed(() => {
  const url = leaf.value?.externalUrl
  return isHttpExternalUrl(url) ? url : ''
})

const openMode = computed(() => (leaf.value?.openMode === 'new_tab' ? 'new_tab' : 'iframe'))
const title = computed(() => leaf.value?.title || '外部看板')
const isNewTab = computed(() => openMode.value === 'new_tab')

function openInNewTab() {
  if (!externalUrl.value) return
  openExternalInNewTab(externalUrl.value)
}

function goPortal() {
  void router.push({ name: 'portal' })
}
</script>

<template>
  <div class="external-view">
    <template v-if="leaf && externalUrl">
      <div v-if="isNewTab" class="external-result-panel">
        <n-result
          status="info"
          :title="title"
          description="该看板配置为新窗口打开，请点击下方按钮继续访问。"
        >
          <template #footer>
            <n-space justify="center">
              <n-button type="primary" @click="openInNewTab">
                <template #icon>
                  <n-icon><OpenOutline /></n-icon>
                </template>
                在新窗口打开
              </n-button>
              <n-button secondary @click="goPortal">
                <template #icon>
                  <n-icon><HomeOutline /></n-icon>
                </template>
                返回门户
              </n-button>
            </n-space>
          </template>
        </n-result>
      </div>
      <div v-else class="external-view-hosted" aria-hidden="true" />
    </template>

    <div v-else class="external-result-panel">
      <n-result
        status="warning"
        title="外链看板不可用"
        description="该外链菜单不存在、已停用，或外链地址配置无效。请返回门户重试，或联系管理员检查菜单配置。"
      >
        <template #footer>
          <n-space justify="center">
            <n-button type="primary" @click="goPortal">
              <template #icon>
                <n-icon><HomeOutline /></n-icon>
              </template>
              返回门户
            </n-button>
          </n-space>
        </template>
      </n-result>
    </div>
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

.external-view-hosted {
  flex: 1 1 auto;
}

.external-result-panel {
  flex: 1 1 auto;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px 20px;
}

.external-result-panel :deep(.n-result) {
  width: 100%;
  max-width: 560px;
  padding: 28px 24px;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--card);
  box-shadow: var(--shadow);
}
</style>
