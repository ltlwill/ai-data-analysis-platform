import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { menuApi, type MenuNode } from '../api/menu'
import {
  MENU_TREE,
  cachedRouteNamesOf,
  menuContainsExternal,
  menuContainsRoute,
  menuTrailFor,
  normalizeMenuIcon,
  visibleMenuTree,
  visiblePortalModules,
  type MenuItem,
  type MenuLeaf,
  type MenuTrail,
  type PortalModule,
} from '../config/menu'
import { useAuthStore } from './auth'

function toLeaf(node: MenuNode): MenuLeaf {
  const external = node.linkType === 'external'
  return {
    id: node.id,
    routeName: external ? '' : (node.routeName ?? ''),
    linkType: external ? 'external' : 'internal',
    externalUrl: external ? (node.externalUrl ?? '') : undefined,
    openMode: node.openMode === 'new_tab' ? 'new_tab' : 'iframe',
    title: node.title,
    icon: normalizeMenuIcon(node.icon),
    permission: node.permissionCode ?? undefined,
    desc: node.description ?? '',
    order: node.sort,
    showInPortal: node.showInPortal,
    cacheEnabled: node.cacheEnabled === true && (!external || node.openMode !== 'new_tab'),
  }
}

function toMenuTree(nodes: MenuNode[]): MenuItem[] {
  const sorted = [...nodes].sort((a, b) => a.sort - b.sort || a.id - b.id)
  const result: MenuItem[] = []
  for (const node of sorted) {
    if (node.nodeType === 'group') {
      const children = [...(node.children ?? [])]
        .sort((a, b) => a.sort - b.sort || a.id - b.id)
        .map(toLeaf)
      result.push({
        key: `menu-${node.id}`,
        title: node.title,
        icon: normalizeMenuIcon(node.icon),
        order: node.sort,
        children,
      })
    } else if (node.routeName || (node.linkType === 'external' && node.externalUrl)) {
      result.push(toLeaf(node))
    }
  }
  return result
}

export const useMenuStore = defineStore('menu', () => {
  const auth = useAuthStore()
  const sourceTree = ref<MenuItem[]>([...MENU_TREE])
  const loaded = ref(false)
  const loading = ref(false)
  const fallback = ref(false)
  let seq = 0

  const visibleTree = computed<MenuItem[]>(() => {
    // 服务端菜单已按权限过滤，前端不再二次过滤，避免 auth 权限未就绪时误隐藏
    if (loaded.value && !fallback.value) return sourceTree.value
    return visibleMenuTree(sourceTree.value, code => auth.hasPermission(code))
  })

  const portalModules = computed<PortalModule[]>(() => {
    if (loaded.value && !fallback.value) {
      return visiblePortalModules(sourceTree.value, () => true)
    }
    return visiblePortalModules(sourceTree.value, code => auth.hasPermission(code))
  })

  const cachedRouteNames = computed<string[]>(() => cachedRouteNamesOf(visibleTree.value))

  async function load(force = false): Promise<void> {
    if (loaded.value && !force) return
    loading.value = true
    const currentSeq = ++seq
    try {
      const nodes = await menuApi.current()
      if (currentSeq !== seq) return
      sourceTree.value = toMenuTree(nodes)
      fallback.value = false
      loaded.value = true
    } catch {
      if (currentSeq !== seq) return
      sourceTree.value = [...MENU_TREE]
      fallback.value = true
      loaded.value = true
    } finally {
      if (currentSeq === seq) {
        loading.value = false
      }
    }
  }

  function reset() {
    seq += 1
    sourceTree.value = [...MENU_TREE]
    loaded.value = false
    loading.value = false
    fallback.value = false
  }

  function trailFor(routeName?: string | null): MenuTrail | null {
    return menuTrailFor(routeName, sourceTree.value)
  }

  function canAccessRoute(routeName?: string | null): boolean {
    return menuContainsRoute(visibleTree.value, routeName)
  }

  function canAccessExternal(menuId: number): boolean {
    return menuContainsExternal(visibleTree.value, menuId)
  }

  return {
    loaded,
    loading,
    fallback,
    visibleTree,
    portalModules,
    cachedRouteNames,
    load,
    reset,
    trailFor,
    canAccessRoute,
    canAccessExternal,
  }
})
