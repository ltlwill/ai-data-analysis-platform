<script setup lang="ts">
import { computed, h, nextTick, onBeforeUnmount, onMounted, ref, watch, type Component } from 'vue'
import {
  NAvatar,
  NButton,
  NDropdown,
  NIcon,
  NMenu,
  NModal,
  useDialog,
  useMessage,
  type DropdownOption,
  type MenuOption,
} from 'naive-ui'
import {
  ChevronBackOutline,
  ChevronDownOutline,
  ChevronForwardOutline,
  ContractOutline,
  ExpandOutline,
  LinkOutline,
  LogOutOutline,
  OpenOutline,
  PersonOutline,
  RefreshOutline,
} from '@vicons/ionicons5'
import { useRoute, useRouter } from 'vue-router'
import { authApi } from '../api/auth'
import ThemeSwitcher from '../components/ThemeSwitcher.vue'
import {
  externalMenuKey,
  findExternalLeafById,
  findMenuLeafByKey,
  isMenuGroup,
  menuIcon,
  menuLeafKey,
  type MenuLeaf,
} from '../config/menu'
import { useAuthStore } from '../stores/auth'
import { useMenuStore } from '../stores/menu'
import { isHttpExternalUrl, openExternalInNewTab } from '../utils/externalLink'
import ExternalBoardPane from '../views/ExternalBoardPane.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const menuStore = useMenuStore()
const message = useMessage()
const dialog = useDialog()
const collapsed = ref(false)
const contentRef = ref<HTMLElement | null>(null)
const profileOpen = ref(false)
const pageFullscreen = ref(false)
const fullscreenExitVisible = ref(true)
const refreshingCurrent = ref(false)
const viewRefreshKeys = ref<Record<string, number>>({})
const cachedExternalIds = ref<number[]>([])
const externalCacheEpoch = ref(0)
const MAX_CACHED_EXTERNAL_PANES = 6
let externalPaneUseTick = 0
const externalPaneLastUsed = new Map<number, number>()
const scrollPositions = new Map<string, number>()
const FULLSCREEN_EXIT_IDLE_MS = 2600
let fullscreenExitTimer: number | null = null
let cacheClearing = false

function routeComponentName(routeName: string): string | null {
  const record = router.getRoutes().find(item => item.name === routeName)
  const component = record?.components?.default
  if (!component) return null
  const candidate = component as unknown as { name?: string; __name?: string }
  const name = candidate.name ?? candidate.__name
  return typeof name === 'string' && name ? name : null
}

const configuredCacheNames = computed<string[]>(() => {
  const names = menuStore.cachedRouteNames
    .map(routeName => routeComponentName(routeName))
    .filter((name): name is string => Boolean(name))
  return [...new Set(names)]
})

const suppressedCacheNames = ref<string[]>([])
const cachedViewNames = computed<string[]>(() =>
  configuredCacheNames.value.filter(name => !suppressedCacheNames.value.includes(name)),
)

const activeExternalMenuId = computed<number | null>(() => {
  if (route.name !== 'external-view') return null
  const raw = Array.isArray(route.params.menuId) ? route.params.menuId[0] : route.params.menuId
  const menuId = Number(raw)
  return Number.isInteger(menuId) && menuId > 0 ? menuId : null
})

const activeExternalLeaf = computed(() => {
  if (activeExternalMenuId.value == null) return null
  return findExternalLeafById(menuStore.visibleTree, activeExternalMenuId.value)
})

const activeExternalIframe = computed(() => {
  const leaf = activeExternalLeaf.value
  if (!leaf || leaf.linkType !== 'external') return false
  if ((leaf.openMode ?? 'iframe') !== 'iframe') return false
  return isHttpExternalUrl(leaf.externalUrl)
})

const hostHandlesActiveRoute = computed(() => activeExternalIframe.value)

const activeMenuKey = computed<string | null>(() => {
  if (route.name === 'external-view') {
    return activeExternalMenuId.value != null ? externalMenuKey(activeExternalMenuId.value) : null
  }
  return typeof route.name === 'string' ? route.name : null
})

const currentRouteName = computed(() => activeMenuKey.value ?? route.fullPath)

const currentKeepAliveName = computed(() => {
  if (typeof route.name !== 'string') return null
  const componentName = routeComponentName(route.name)
  if (!componentName || !configuredCacheNames.value.includes(componentName)) return null
  return componentName
})

const viewKey = computed(() => {
  const key = currentRouteName.value
  return `${key}:${viewRefreshKeys.value[key] ?? 0}`
})

function isCacheableExternal(menuId: number): boolean {
  const leaf = findExternalLeafById(menuStore.visibleTree, menuId)
  return Boolean(
    leaf
      && leaf.linkType === 'external'
      && (leaf.openMode ?? 'iframe') === 'iframe'
      && leaf.cacheEnabled
      && isHttpExternalUrl(leaf.externalUrl),
  )
}

function touchExternalPane(menuId: number) {
  externalPaneLastUsed.set(menuId, ++externalPaneUseTick)
}

function syncExternalPanes() {
  const valid = cachedExternalIds.value.filter((id) => {
    const cacheable = isCacheableExternal(id)
    if (!cacheable) {
      externalPaneLastUsed.delete(id)
    }
    return cacheable
  })
  const activeId = activeExternalIframe.value ? activeExternalMenuId.value : null
  const cacheableActiveId =
    activeId != null && activeExternalLeaf.value?.cacheEnabled ? activeId : null
  if (cacheableActiveId != null) {
    if (!valid.includes(cacheableActiveId)) {
      valid.push(cacheableActiveId)
    }
    touchExternalPane(cacheableActiveId)
  }
  if (valid.length > MAX_CACHED_EXTERNAL_PANES) {
    const evictCount = valid.length - MAX_CACHED_EXTERNAL_PANES
    const evictable = valid
      .filter(id => id !== cacheableActiveId)
      .sort((a, b) => (externalPaneLastUsed.get(a) ?? 0) - (externalPaneLastUsed.get(b) ?? 0))
      .slice(0, evictCount)
    const evictSet = new Set(evictable)
    evictable.forEach(id => externalPaneLastUsed.delete(id))
    cachedExternalIds.value = valid.filter(id => !evictSet.has(id))
    return
  }
  cachedExternalIds.value = valid
}

watch(
  [activeExternalIframe, activeExternalMenuId, () => menuStore.visibleTree],
  syncExternalPanes,
  { immediate: true },
)

const externalPaneIds = computed<number[]>(() => {
  const ids = [...cachedExternalIds.value]
  const activeId = activeExternalIframe.value ? activeExternalMenuId.value : null
  if (activeId != null && !ids.includes(activeId)) ids.push(activeId)
  return ids
})

function externalPaneKey(menuId: number): string {
  const refreshKey = viewRefreshKeys.value[externalMenuKey(menuId)] ?? 0
  return `${menuId}:${externalCacheEpoch.value}:${refreshKey}`
}

const permissionSignature = computed(() => auth.permissions.slice().sort().join('|'))

function resolveScrollKey(fullPath: string) {
  const resolved = router.resolve(fullPath)
  if (resolved.name === 'external-view') {
    const raw = Array.isArray(resolved.params.menuId) ? resolved.params.menuId[0] : resolved.params.menuId
    const menuId = Number(raw)
    return Number.isInteger(menuId) && menuId > 0 ? externalMenuKey(menuId) : resolved.fullPath
  }
  return typeof resolved.name === 'string' ? resolved.name : fullPath
}

async function clearCachedViews() {
  if (cacheClearing) return
  cacheClearing = true
  try {
    cachedExternalIds.value = []
    externalPaneLastUsed.clear()
    externalCacheEpoch.value += 1
    const names = [...configuredCacheNames.value]
    if (!names.length) return
    suppressedCacheNames.value = [...new Set([...suppressedCacheNames.value, ...names])]
    await nextTick()
    suppressedCacheNames.value = suppressedCacheNames.value.filter(name => !names.includes(name))
    await nextTick()
  } finally {
    cacheClearing = false
  }
}

async function refreshCurrentView() {
  if (refreshingCurrent.value) return
  refreshingCurrent.value = true
  const routeKey = currentRouteName.value
  const cacheName = currentKeepAliveName.value
  try {
    if (cacheName) {
      suppressedCacheNames.value = [...new Set([...suppressedCacheNames.value, cacheName])]
      await nextTick()
      viewRefreshKeys.value = {
        ...viewRefreshKeys.value,
        [routeKey]: (viewRefreshKeys.value[routeKey] ?? 0) + 1,
      }
      await nextTick()
      suppressedCacheNames.value = suppressedCacheNames.value.filter(name => name !== cacheName)
      await nextTick()
    } else {
      viewRefreshKeys.value = {
        ...viewRefreshKeys.value,
        [routeKey]: (viewRefreshKeys.value[routeKey] ?? 0) + 1,
      }
      await nextTick()
    }
    syncChartSize()
    message.success('当前页面已刷新')
  } finally {
    refreshingCurrent.value = false
  }
}

function clearFullscreenExitTimer() {
  if (fullscreenExitTimer !== null) {
    window.clearTimeout(fullscreenExitTimer)
    fullscreenExitTimer = null
  }
}

function scheduleFullscreenExitHide() {
  clearFullscreenExitTimer()
  if (!pageFullscreen.value) return
  fullscreenExitTimer = window.setTimeout(() => {
    fullscreenExitVisible.value = false
    fullscreenExitTimer = null
  }, FULLSCREEN_EXIT_IDLE_MS)
}

function keepFullscreenExitVisible() {
  clearFullscreenExitTimer()
  fullscreenExitVisible.value = true
}

function onFullscreenPointerMove() {
  if (!pageFullscreen.value) return
  fullscreenExitVisible.value = true
  scheduleFullscreenExitHide()
}

function onExitButtonLeave() {
  scheduleFullscreenExitHide()
}

watch(pageFullscreen, (active) => {
  clearFullscreenExitTimer()
  if (active) {
    fullscreenExitVisible.value = true
    scheduleFullscreenExitHide()
  } else {
    fullscreenExitVisible.value = true
  }
})

function syncChartSize() {
  void nextTick(() => {
    requestAnimationFrame(() => {
      window.dispatchEvent(new Event('resize'))
    })
  })
}

async function enterFullscreen() {
  if (pageFullscreen.value) return
  pageFullscreen.value = true
  syncChartSize()
  const root = document.documentElement
  if (root.requestFullscreen) {
    try {
      await root.requestFullscreen()
    } catch {
      // 浏览器拒绝原生全屏时保留布局沉浸模式
    }
  }
}

function exitFullscreen() {
  if (!pageFullscreen.value) return
  pageFullscreen.value = false
  syncChartSize()
  if (document.fullscreenElement === document.documentElement) {
    void document.exitFullscreen().catch(() => {})
  }
}

function toggleFullscreen() {
  if (pageFullscreen.value) {
    exitFullscreen()
    return
  }
  void enterFullscreen()
}

function onFullscreenChange() {
  if (document.fullscreenElement === document.documentElement) return
  if (!pageFullscreen.value) return
  pageFullscreen.value = false
  syncChartSize()
}

function onFullscreenKeydown(event: KeyboardEvent) {
  if (event.key !== 'Escape') return
  if (pageFullscreen.value && document.fullscreenElement !== document.documentElement) {
    exitFullscreen()
  }
}

onMounted(() => {
  document.addEventListener('fullscreenchange', onFullscreenChange)
  window.addEventListener('keydown', onFullscreenKeydown)
  window.addEventListener('pointermove', onFullscreenPointerMove, { passive: true })
})

onBeforeUnmount(() => {
  clearFullscreenExitTimer()
  document.removeEventListener('fullscreenchange', onFullscreenChange)
  window.removeEventListener('keydown', onFullscreenKeydown)
  window.removeEventListener('pointermove', onFullscreenPointerMove)
  if (document.fullscreenElement === document.documentElement) {
    void document.exitFullscreen().catch(() => {})
  }
})

watch(
  () => route.fullPath,
  (to, from) => {
    if (contentRef.value && from) {
      scrollPositions.set(resolveScrollKey(from), contentRef.value.scrollTop)
    }
    if (pageFullscreen.value) exitFullscreen()
    const targetScroll = scrollPositions.get(resolveScrollKey(to)) ?? 0
    void nextTick(() => {
      if (contentRef.value) contentRef.value.scrollTop = targetScroll
    })
    syncChartSize()
  },
  { flush: 'sync' },
)

watch(permissionSignature, () => {
  void clearCachedViews()
  syncChartSize()
})

function renderIcon(icon: Component, size = 18) {
  return () => h(NIcon, { size }, { default: () => h(icon) })
}

function groupKey(key: string) {
  return `group:${key}`
}

const visibleMenu = computed(() => menuStore.visibleTree)

function openExternalLeafInNewTab(leaf: MenuLeaf, event?: Event) {
  event?.preventDefault()
  event?.stopPropagation()
  const url = leaf.externalUrl ?? ''
  if (!isHttpExternalUrl(url)) {
    message.error('该外链菜单地址配置无效，请联系管理员检查')
    return
  }
  openExternalInNewTab(url)
}

function renderLeafLabel(leaf: MenuLeaf) {
  if (leaf.linkType !== 'external') return leaf.title
  return () => {
    const content = [
      h('span', { class: 'menu-leaf-title' }, leaf.title),
      h(
        NIcon,
        { size: 13, class: 'menu-leaf-external-mark' },
        { default: () => h(LinkOutline) },
      ),
    ]
    if (!collapsed.value) {
      content.push(
        h(
          'button',
          {
            type: 'button',
            class: 'menu-leaf-open',
            title: '在新窗口打开',
            'aria-label': `在新窗口打开${leaf.title}`,
            onClick: (event: MouseEvent) => openExternalLeafInNewTab(leaf, event),
          },
          [h(NIcon, { size: 14 }, { default: () => h(OpenOutline) })],
        ),
      )
    }
    return h('span', { class: 'menu-leaf-label' }, content)
  }
}

const menuOptions = computed<MenuOption[]>(() =>
  visibleMenu.value.map(item =>
    isMenuGroup(item)
      ? {
          label: item.title,
          key: groupKey(item.key),
          icon: renderIcon(menuIcon(item.icon)),
          children: item.children.map(leaf => ({
            label: renderLeafLabel(leaf),
            key: menuLeafKey(leaf),
            icon: renderIcon(menuIcon(leaf.icon)),
          })),
        }
      : {
          label: renderLeafLabel(item),
          key: menuLeafKey(item),
          icon: renderIcon(menuIcon(item.icon)),
        },
  ),
)

const expandedKeys = ref<string[]>([])
let expandedInitialized = false

watch(
  visibleMenu,
  (items) => {
    if (expandedInitialized) return
    const keys = items.filter(isMenuGroup).map(group => groupKey(group.key))
    const [firstKey] = keys
    if (!firstKey) return
    expandedKeys.value = [firstKey]
    expandedInitialized = true
  },
  { immediate: true },
)

const activeKey = computed(() => activeMenuKey.value)
const currentTrail = computed(() => menuStore.trailFor(activeKey.value))

watch(
  () => currentTrail.value?.groupKey,
  (group) => {
    if (!group || !visibleMenu.value.some(item => isMenuGroup(item) && item.key === group)) {
      return
    }
    const key = groupKey(group)
    if (!expandedKeys.value.includes(key)) {
      expandedKeys.value = [...expandedKeys.value, key]
    }
  },
  { immediate: true },
)

function onSelect(key: string) {
  const leaf = findMenuLeafByKey(visibleMenu.value, key)
  if (!leaf) return
  if (leaf.linkType === 'external') {
    const url = leaf.externalUrl ?? ''
    if (!isHttpExternalUrl(url)) {
      message.error('该外链菜单地址配置无效，请联系管理员检查')
      return
    }
    if (leaf.openMode === 'new_tab') {
      openExternalInNewTab(url)
      return
    }
    if (leaf.id != null) {
      void router.push({ name: 'external-view', params: { menuId: String(leaf.id) } })
    }
    return
  }
  if (leaf.routeName) {
    void router.push({ name: leaf.routeName })
  }
}

function onExpandedKeysChange(keys: Array<string | number>) {
  expandedKeys.value = keys.map(String)
}

const initial = computed(() => (auth.user?.name || auth.user?.empNo || '?').slice(0, 1))

const isAdmin = computed(() => auth.hasPermission('system:admin'))
const permissionSummary = computed(() => {
  if (auth.permissions.includes('*')) return '全部权限'
  return `${auth.permissions.length} 项`
})

const userMenuOptions: DropdownOption[] = [
  { key: 'profile', label: '个人信息', icon: renderIcon(PersonOutline, 16) },
  { type: 'divider', key: 'divider' },
  { key: 'logout', label: '退出登录', icon: renderIcon(LogOutOutline, 16) },
]

function onUserMenuSelect(key: string | number) {
  if (key === 'profile') {
    profileOpen.value = true
  } else if (key === 'logout') {
    dialog.warning({
      title: '退出登录',
      content: '确认退出当前账号？',
      positiveText: '退出',
      negativeText: '取消',
      onPositiveClick: () => {
        void logout()
      },
    })
  }
}

async function logout() {
  try {
    await authApi.logout()
  } catch {
    // 退出接口失败不影响本地会话清理
  }
  auth.logout()
  menuStore.reset()
  message.success('已退出登录')
  await router.replace({ name: 'login' })
}
</script>

<template>
  <div class="portal-shell" :class="{ 'is-page-fullscreen': pageFullscreen }">
    <aside class="portal-sider" :class="{ 'is-collapsed': collapsed }">
      <div class="portal-brand">
        <span class="brand-mark">BI</span>
        <span class="brand-text">
          <span class="brand-name">数据分析平台</span>
          <span class="brand-sub">BI WORKSPACE</span>
        </span>
      </div>
      <div class="sider-menu-scroll">
        <n-menu
          :value="activeKey"
          :options="menuOptions"
          :collapsed="collapsed"
          :collapsed-width="48"
          :collapsed-icon-size="20"
          :icon-size="18"
          :indent="18"
          :expanded-keys="expandedKeys"
          @update:value="onSelect"
          @update:expanded-keys="onExpandedKeysChange"
        />
      </div>
    </aside>

    <div class="portal-main">
      <header class="portal-topbar">
        <div class="topbar-left">
          <n-button
            quaternary
            circle
            class="topbar-toggle"
            :aria-label="collapsed ? '展开菜单' : '收起菜单'"
            :title="collapsed ? '展开菜单' : '收起菜单'"
            @click="collapsed = !collapsed"
          >
            <template #icon>
              <n-icon :size="20">
                <chevron-back-outline v-if="!collapsed" />
                <chevron-forward-outline v-else />
              </n-icon>
            </template>
          </n-button>
          <div class="topbar-crumb">
            <span v-if="currentTrail?.group" class="crumb-group">{{ currentTrail.group }}</span>
            <span v-if="currentTrail?.group && currentTrail?.title" class="crumb-sep">/</span>
            <span class="crumb-title">{{ currentTrail?.title }}</span>
          </div>
        </div>
        <div v-if="auth.user" class="topbar-user">
          <n-button
            quaternary
            size="small"
            :loading="refreshingCurrent"
            aria-label="刷新当前页"
            title="刷新当前页"
            @click="refreshCurrentView"
          >
            <template #icon>
              <n-icon :size="16"><RefreshOutline /></n-icon>
            </template>
          </n-button>
          <n-button
            quaternary
            size="small"
            aria-label="全屏显示"
            title="全屏显示"
            @click="toggleFullscreen"
          >
            <template #icon>
              <n-icon :size="16"><ExpandOutline /></n-icon>
            </template>
          </n-button>
          <ThemeSwitcher compact />
          <n-dropdown
            trigger="click"
            placement="bottom-end"
            :options="userMenuOptions"
            @select="onUserMenuSelect"
          >
            <n-button
              quaternary
              size="small"
              class="topbar-user-trigger"
              :aria-label="`${auth.user.name || auth.user.empNo}，打开用户菜单`"
              :title="`${auth.user.name || auth.user.empNo}`"
            >
              <n-avatar round :size="28" class="user-avatar">{{ initial }}</n-avatar>
              <span class="topbar-user-name">{{ auth.user.name || auth.user.empNo }}</span>
              <n-icon :size="14" class="topbar-user-caret">
                <ChevronDownOutline />
              </n-icon>
            </n-button>
          </n-dropdown>
        </div>
      </header>
      <main ref="contentRef" class="portal-content">
        <div v-show="!hostHandlesActiveRoute" class="portal-route-host">
          <router-view v-slot="{ Component }">
            <keep-alive :include="cachedViewNames" :max="6">
              <component :is="Component" :key="viewKey" />
            </keep-alive>
          </router-view>
        </div>
        <div v-show="hostHandlesActiveRoute" class="external-pane-host">
          <ExternalBoardPane
            v-for="menuId in externalPaneIds"
            :key="externalPaneKey(menuId)"
            v-show="menuId === activeExternalMenuId"
            :menu-id="menuId"
          />
        </div>
      </main>
    </div>
    <transition name="fullscreen-exit">
      <n-button
        v-show="pageFullscreen && fullscreenExitVisible"
        size="small"
        class="fullscreen-exit-btn"
        title="退出全屏（Esc）"
        aria-label="退出全屏"
        @mouseenter="keepFullscreenExitVisible"
        @mouseleave="onExitButtonLeave"
        @click="exitFullscreen"
      >
        <template #icon>
          <n-icon :size="15"><ContractOutline /></n-icon>
        </template>
        退出全屏
      </n-button>
    </transition>
    <n-modal
      v-model:show="profileOpen"
      preset="card"
      title="个人信息"
      style="width: min(420px, 94vw)"
      :bordered="false"
    >
      <div v-if="auth.user" class="profile-head">
        <n-avatar round :size="52" class="profile-avatar">{{ initial }}</n-avatar>
        <div class="profile-head-text">
          <div class="profile-name">{{ auth.user.name || '-' }}</div>
          <div class="profile-no">{{ auth.user.empNo || '-' }}</div>
        </div>
      </div>
      <div v-if="auth.user" class="profile-rows">
        <div class="profile-row">
          <span class="profile-label">姓名</span>
          <span class="profile-value">{{ auth.user.name || '-' }}</span>
        </div>
        <div class="profile-row">
          <span class="profile-label">工号</span>
          <span class="profile-value">{{ auth.user.empNo || '-' }}</span>
        </div>
        <div class="profile-row">
          <span class="profile-label">在职状态</span>
          <span class="profile-value">{{ auth.user.workStatus || '-' }}</span>
        </div>
        <div class="profile-row">
          <span class="profile-label">权限范围</span>
          <span class="profile-value">
            {{ isAdmin ? '超级管理员' : '已授权用户' }}
            <span class="profile-perm-count">（{{ permissionSummary }}）</span>
          </span>
        </div>
      </div>
    </n-modal>
  </div>
</template>

<style scoped>
.portal-shell {
  display: flex;
  height: 100vh;
  overflow: hidden;
  background: var(--bg);
}

.portal-shell.is-page-fullscreen .portal-sider,
.portal-shell.is-page-fullscreen .portal-topbar {
  display: none;
}

.portal-shell.is-page-fullscreen .portal-main {
  width: 100%;
  height: 100vh;
}

.portal-shell.is-page-fullscreen .portal-content {
  height: 100vh;
}

.portal-shell.is-page-fullscreen .portal-content :deep(.external-view) {
  height: 100vh;
  min-height: 0;
}

.external-pane-host {
  height: calc(100vh - var(--topbar-height));
  min-height: 360px;
}

.portal-shell.is-page-fullscreen .external-pane-host {
  height: 100vh;
  min-height: 0;
}

.fullscreen-exit-btn {
  position: fixed;
  top: 14px;
  right: 18px;
  z-index: 50;
  opacity: 0.94;
  box-shadow: var(--shadow-card-modal, 0 6px 18px rgba(0, 0, 0, 0.14));
}

.fullscreen-exit-btn:hover {
  opacity: 1;
}

.fullscreen-exit-enter-active,
.fullscreen-exit-leave-active {
  transition: opacity 0.22s ease;
}

.fullscreen-exit-enter-from,
.fullscreen-exit-leave-to {
  opacity: 0;
}

.portal-sider {
  z-index: 40;
  flex: 0 0 auto;
  display: flex;
  flex-direction: column;
  width: 232px;
  height: 100%;
  overflow: hidden;
  background: var(--sider-bg);
  border-right: 1px solid var(--line);
  transition: width 0.22s ease;
}

.portal-sider.is-collapsed {
  width: 64px;
}

.portal-brand {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 10px;
  height: var(--topbar-height);
  padding: 0 16px;
  border-bottom: 1px solid var(--line);
  font-weight: 700;
  white-space: nowrap;
  overflow: hidden;
}

.brand-mark {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 9px;
  color: var(--on-accent);
  font-size: 13px;
  background: var(--brand-gradient);
}

.brand-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  max-width: 140px;
  overflow: hidden;
  transition: max-width 0.22s ease, opacity 0.16s ease;
}

.brand-name {
  font-size: 14px;
  line-height: 1.2;
  white-space: nowrap;
}

.brand-sub {
  font-size: 8.5px;
  font-weight: 600;
  line-height: 1.1;
  letter-spacing: 1.5px;
  color: var(--muted);
  white-space: nowrap;
}

.portal-sider.is-collapsed .brand-text {
  max-width: 0;
  opacity: 0;
}

.sider-menu-scroll {
  flex: 1 1 auto;
  min-height: 0;
  overflow-x: hidden;
  overflow-y: auto;
  padding: 8px 8px 18px;
  scrollbar-width: thin;
  scrollbar-color: transparent transparent;
}

.portal-sider.is-collapsed .sider-menu-scroll {
  padding: 8px 0 18px;
}

.portal-sider :deep(.menu-leaf-label) {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  width: 100%;
  min-width: 0;
  max-width: 100%;
}

.portal-sider :deep(.menu-leaf-title) {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.portal-sider :deep(.menu-leaf-external-mark) {
  flex: none;
  color: var(--muted);
  opacity: 0.72;
}

.portal-sider :deep(.menu-leaf-open) {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  margin-left: auto;
  padding: 0;
  border: 0;
  border-radius: 6px;
  color: var(--muted);
  background: transparent;
  cursor: pointer;
  opacity: 0;
  visibility: hidden;
  pointer-events: none;
  transition: opacity 0.15s ease, background-color 0.15s ease, color 0.15s ease;
}

.portal-sider :deep(.n-menu-item-content:hover .menu-leaf-open),
.portal-sider :deep(.n-menu-item-content:focus-within .menu-leaf-open) {
  opacity: 1;
  visibility: visible;
  pointer-events: auto;
}

.portal-sider :deep(.menu-leaf-open:hover) {
  color: var(--text);
  background: rgba(127, 127, 127, 0.16);
}

.portal-sider :deep(.menu-leaf-open:focus-visible) {
  outline: 2px solid currentColor;
  outline-offset: 1px;
}

.portal-sider.is-collapsed :deep(.menu-leaf-open) {
  display: none;
}

.portal-sider:hover .sider-menu-scroll {
  scrollbar-color: var(--scroll-thumb-hover) transparent;
}

.sider-menu-scroll::-webkit-scrollbar {
  width: 6px;
  height: 6px;
}

.sider-menu-scroll::-webkit-scrollbar-track {
  background: transparent;
}

.sider-menu-scroll::-webkit-scrollbar-thumb {
  background: transparent;
  border-radius: 999px;
}

.portal-sider:hover .sider-menu-scroll::-webkit-scrollbar-thumb {
  background: var(--scroll-thumb-strong);
}

.sider-menu-scroll::-webkit-scrollbar-thumb:hover {
  background: var(--scroll-thumb-stronger);
}

.sider-menu-scroll :deep(.n-menu--collapsed) {
  margin: 0 auto;
}

.portal-main {
  flex: 1 1 auto;
  min-width: 0;
  min-height: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--bg);
}

.portal-topbar {
  z-index: 35;
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  height: var(--topbar-height);
  padding: 0 20px 0 12px;
  background: var(--topbar-bg);
  border-bottom: 1px solid var(--line);
}

.topbar-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.topbar-toggle {
  flex: none;
}

.topbar-crumb {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.crumb-group {
  color: var(--muted);
}

.crumb-sep {
  color: var(--line-strong);
}

.crumb-title {
  overflow: hidden;
  color: var(--text);
  font-weight: 600;
  text-overflow: ellipsis;
}

.topbar-user {
  flex: none;
  display: flex;
  align-items: center;
  gap: 10px;
}

.topbar-user-trigger {
  height: 34px;
  padding: 0 6px;
}

.topbar-user-trigger :deep(.n-button__content) {
  gap: 8px;
}

.topbar-user-name {
  max-width: 96px;
  overflow: hidden;
  font-size: 13px;
  font-weight: 500;
  line-height: 1.2;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.topbar-user-caret {
  color: var(--muted);
}

.profile-head {
  display: flex;
  align-items: center;
  gap: 14px;
  padding-bottom: 18px;
  margin-bottom: 16px;
  border-bottom: 1px solid var(--line);
}

.profile-avatar {
  flex: none;
  color: var(--on-accent);
  font-size: 20px;
  font-weight: 600;
  background: var(--brand-gradient);
}

.profile-head-text {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.profile-name {
  font-size: 17px;
  font-weight: 650;
  line-height: 1.25;
  color: var(--text);
}

.profile-no {
  font-size: 12.5px;
  color: var(--muted);
}

.profile-rows {
  display: grid;
  gap: 2px;
}

.profile-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 9px 10px;
  border-radius: 8px;
}

.profile-row:nth-child(odd) {
  background: var(--surface-soft, rgba(127, 127, 127, 0.06));
}

.profile-label {
  flex: none;
  font-size: 13px;
  color: var(--muted);
}

.profile-value {
  min-width: 0;
  font-size: 13px;
  font-weight: 500;
  color: var(--text);
  text-align: right;
  word-break: break-all;
}

.profile-perm-count {
  font-weight: 400;
  color: var(--muted);
}

.portal-content {
  flex: 1 1 auto;
  min-width: 0;
  min-height: 0;
  overflow-x: hidden;
  overflow-y: auto;
  scrollbar-gutter: stable;
  scrollbar-width: thin;
  scrollbar-color: var(--scroll-thumb) transparent;
  background: var(--bg);
}

.portal-content::-webkit-scrollbar {
  width: 8px;
  height: 8px;
}

.portal-content::-webkit-scrollbar-track {
  background: transparent;
}

.portal-content::-webkit-scrollbar-thumb {
  background: var(--scroll-thumb);
  border-radius: 999px;
}

.portal-content::-webkit-scrollbar-thumb:hover {
  background: var(--scroll-thumb-hover);
}
</style>
