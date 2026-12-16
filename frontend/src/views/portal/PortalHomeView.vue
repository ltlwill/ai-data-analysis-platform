<script setup lang="ts">
import { computed } from 'vue'
import { NCard, NEmpty, NGrid, NGridItem, NIcon, NTag, useMessage } from 'naive-ui'
import { ArrowForwardOutline } from '@vicons/ionicons5'
import { useRouter } from 'vue-router'
import PageHeader from '../../layouts/PageHeader.vue'
import { menuIcon, type PortalModule } from '../../config/menu'
import { useMenuStore } from '../../stores/menu'
import { isHttpExternalUrl, openExternalInNewTab } from '../../utils/externalLink'

const router = useRouter()
const menuStore = useMenuStore()
const message = useMessage()

const cards = computed<PortalModule[]>(() => menuStore.portalModules)

function open(card: PortalModule) {
  if (card.linkType === 'external') {
    if (!isHttpExternalUrl(card.externalUrl)) {
      message.error('该外链菜单地址配置无效，请联系管理员检查')
      return
    }
    if (card.openMode === 'new_tab') {
      openExternalInNewTab(card.externalUrl)
      return
    }
    if (card.menuId != null) {
      void router.push({ name: 'external-view', params: { menuId: String(card.menuId) } })
    }
    return
  }
  if (card.routeName) {
    void router.push({ name: card.routeName })
  }
}
</script>

<template>
  <div class="portal-home">
    <PageHeader title="业务门户" subtitle="选择已开通的业务模块开始使用" />
    <main class="portal-body">
      <n-grid v-if="cards.length" :cols="3" responsive="screen" :x-gap="16" :y-gap="16">
        <n-grid-item v-for="card in cards" :key="card.key">
          <n-card hoverable class="biz-card" @click="open(card)">
            <div class="biz-card-head">
              <span class="biz-card-icon">
                <n-icon :size="22"><component :is="menuIcon(card.icon)" /></n-icon>
              </span>
              <div class="biz-card-title">
                <h3>{{ card.title }}</h3>
                <n-tag v-if="card.linkType === 'external'" size="tiny" :bordered="false" type="warning">
                  外链
                </n-tag>
                <n-tag v-if="card.group" size="tiny" :bordered="false" type="info">
                  {{ card.group }}
                </n-tag>
              </div>
            </div>
            <p>{{ card.desc }}</p>
            <span class="biz-card-link">
              {{
                card.linkType === 'external'
                  ? card.openMode === 'new_tab'
                    ? '新窗口打开'
                    : '进入看板'
                  : '进入模块'
              }}
              <n-icon :size="13"><arrow-forward-outline /></n-icon>
            </span>
          </n-card>
        </n-grid-item>
      </n-grid>
      <n-empty v-else description="当前账号还没有可访问的模块，请联系管理员开通" />
    </main>
  </div>
</template>

<style scoped>
.portal-home {
  min-height: calc(100vh - var(--topbar-height));
}

.portal-body {
  padding: 28px;
}

.biz-card {
  cursor: pointer;
}

.biz-card-head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.biz-card-icon {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border-radius: 10px;
  color: var(--accent);
  background: var(--accent-soft);
}

.biz-card-title {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
}

.biz-card h3 {
  margin: 0;
  font-size: 17px;
}

.biz-card p {
  min-height: 40px;
  margin: 0 0 14px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--muted);
}

.biz-card-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  color: var(--accent);
}
</style>
