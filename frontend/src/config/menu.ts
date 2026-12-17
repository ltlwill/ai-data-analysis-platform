import type { Component } from 'vue'
import {
  AppsOutline,
  BarChartOutline,
  BriefcaseOutline,
  CalendarOutline,
  CartOutline,
  CashOutline,
  CubeOutline,
  DocumentLockOutline,
  DocumentTextOutline,
  FolderOpenOutline,
  GridOutline,
  HomeOutline,
  KeyOutline,
  LayersOutline,
  ListOutline,
  MenuOutline,
  PeopleOutline,
  PieChartOutline,
  SettingsOutline,
  ShieldCheckmarkOutline,
  SpeedometerOutline,
  StatsChartOutline,
  TimeOutline,
  TrendingUpOutline,
} from '@vicons/ionicons5'

const MENU_ICONS = {
  home: HomeOutline,
  dashboard: BarChartOutline,
  chart: StatsChartOutline,
  pie: PieChartOutline,
  stats: StatsChartOutline,
  trending: TrendingUpOutline,
  time: TimeOutline,
  people: PeopleOutline,
  calendar: CalendarOutline,
  folder: FolderOpenOutline,
  document: DocumentTextOutline,
  lockdoc: DocumentLockOutline,
  list: ListOutline,
  layers: LayersOutline,
  grid: GridOutline,
  apps: AppsOutline,
  menu: MenuOutline,
  shield: ShieldCheckmarkOutline,
  key: KeyOutline,
  settings: SettingsOutline,
  briefcase: BriefcaseOutline,
  cube: CubeOutline,
  cart: CartOutline,
  cash: CashOutline,
  speed: SpeedometerOutline,
}

export type MenuIconKey = keyof typeof MENU_ICONS

export const MENU_ICON_OPTIONS: ReadonlyArray<{ value: MenuIconKey; label: string }> = [
  { value: 'home', label: '首页' },
  { value: 'dashboard', label: '看板' },
  { value: 'chart', label: '图表' },
  { value: 'pie', label: '饼图' },
  { value: 'stats', label: '统计' },
  { value: 'trending', label: '趋势' },
  { value: 'time', label: '工时 / 时钟' },
  { value: 'people', label: '人员' },
  { value: 'calendar', label: '日历' },
  { value: 'folder', label: '文件夹' },
  { value: 'document', label: '文档' },
  { value: 'lockdoc', label: '受保护文档' },
  { value: 'list', label: '列表' },
  { value: 'layers', label: '层级' },
  { value: 'grid', label: '网格' },
  { value: 'apps', label: '应用' },
  { value: 'menu', label: '菜单' },
  { value: 'shield', label: '权限' },
  { value: 'key', label: '密钥' },
  { value: 'settings', label: '设置' },
  { value: 'briefcase', label: '业务' },
  { value: 'cube', label: '数据' },
  { value: 'cart', label: '采购' },
  { value: 'cash', label: '财务' },
  { value: 'speed', label: '仪表盘' },
]

export function isMenuIconKey(value: string | null | undefined): value is MenuIconKey {
  return !!value && value in MENU_ICONS
}

export function normalizeMenuIcon(key: string | null | undefined): MenuIconKey {
  return isMenuIconKey(key) ? key : 'grid'
}

export function menuIcon(key: string | null | undefined): Component {
  return isMenuIconKey(key) ? MENU_ICONS[key] : GridOutline
}

export interface MenuLeaf {
  id?: number
  routeName: string
  linkType?: 'internal' | 'external'
  externalUrl?: string
  openMode?: 'iframe' | 'new_tab'
  title: string
  icon: MenuIconKey
  permission?: string
  desc?: string
  order?: number
  showInPortal?: boolean
  cacheEnabled?: boolean
}

export function externalMenuKey(menuId: number): string {
  return `external-${menuId}`
}

export function isExternalLeaf(leaf: MenuLeaf): boolean {
  return leaf.linkType === 'external'
}

export function menuLeafKey(leaf: MenuLeaf): string {
  return isExternalLeaf(leaf) && leaf.id != null ? externalMenuKey(leaf.id) : leaf.routeName
}

export interface MenuGroup {
  key: string
  title: string
  icon: MenuIconKey
  order?: number
  children: MenuLeaf[]
}

export type MenuItem = MenuGroup | MenuLeaf

export interface PageResource {
  routeName: string
  title: string
  icon: MenuIconKey
  desc: string
  permission?: string
  core?: boolean
}

/** 已在前端路由中注册的页面清单，菜单管理只能绑定其中的 routeName */
export const PAGE_CATALOG: readonly PageResource[] = [
  {
    routeName: 'portal',
    title: '门户首页',
    icon: 'home',
    desc: '登录后的默认首页',
    core: true,
  },
  {
    routeName: 'work-hours',
    title: '工时分析',
    icon: 'time',
    desc: '缺填、错填与人员填报动态',
    permission: 'workhours:view',
  },
  {
    routeName: 'hr',
    title: '人事分析',
    icon: 'people',
    desc: '组织、编制与人员结构分析（建设中）',
    permission: 'hr:view',
  },
  {
    routeName: 'hr-salary',
    title: '薪酬分析',
    icon: 'cash',
    desc: '薪酬成本、人均水平与人员薪资明细',
    permission: 'hr:salary:view',
  },
  {
    routeName: 'system-access',
    title: '权限分配',
    icon: 'shield',
    desc: '按人员分配业务与操作权限',
    permission: 'system:access:manage',
  },
  {
    routeName: 'system-menu',
    title: '菜单管理',
    icon: 'menu',
    desc: '可视化配置侧边栏与门户菜单',
    permission: 'system:menu:manage',
    core: true,
  },
]

export function findPageResource(routeName?: string | null): PageResource | undefined {
  if (!routeName) return undefined
  return PAGE_CATALOG.find(page => page.routeName === routeName)
}

/** 接口不可用时的兜底静态菜单，保持与 bi_menu 种子数据一致 */
export const MENU_TREE: readonly MenuItem[] = [
  {
    routeName: 'portal',
    title: '门户首页',
    icon: 'home',
    order: 0,
    showInPortal: false,
  },
  {
    key: 'business-dashboard',
    title: '业务看板',
    icon: 'dashboard',
    order: 10,
    children: [
      {
        routeName: 'work-hours',
        title: '工时分析',
        icon: 'time',
        permission: 'workhours:view',
        desc: '缺填、错填与人员填报动态',
        order: 10,
        cacheEnabled: true,
      },
    ],
  },
  {
    key: 'hr-directory',
    title: '人事',
    icon: 'people',
    order: 15,
    children: [
      {
        routeName: 'hr',
        title: '人事分析',
        icon: 'people',
        permission: 'hr:view',
        desc: '组织、编制与人员结构分析（建设中）',
        order: 10,
        cacheEnabled: true,
      },
      {
        routeName: 'hr-salary',
        title: '薪酬分析',
        icon: 'cash',
        permission: 'hr:salary:view',
        desc: '薪酬成本、人均水平与人员薪资明细',
        order: 20,
        cacheEnabled: true,
      },
    ],
  },
  {
    key: 'system',
    title: '系统管理',
    icon: 'settings',
    order: 20,
    children: [
      {
        routeName: 'system-access',
        title: '权限分配',
        icon: 'shield',
        permission: 'system:access:manage',
        desc: '按人员分配业务与操作权限',
        order: 10,
      },
      {
        routeName: 'system-menu',
        title: '菜单管理',
        icon: 'menu',
        permission: 'system:menu:manage',
        desc: '可视化配置侧边栏与门户菜单',
        order: 20,
      },
    ],
  },
]

export function isMenuGroup(item: MenuItem): item is MenuGroup {
  return 'children' in item
}

function sortedByOrder<T extends { order?: number }>(items: readonly T[]): T[] {
  return [...items].sort((a, b) => (a.order ?? 0) - (b.order ?? 0))
}

function canAccess(leaf: MenuLeaf, hasPermission: (code: string) => boolean): boolean {
  return !leaf.permission || hasPermission(leaf.permission)
}

export function visibleMenuTree(
  source: readonly MenuItem[],
  hasPermission: (code: string) => boolean,
): MenuItem[] {
  const result: MenuItem[] = []
  for (const item of sortedByOrder(source)) {
    if (isMenuGroup(item)) {
      const children = sortedByOrder(item.children).filter(leaf => canAccess(leaf, hasPermission))
      if (children.length) {
        result.push({ ...item, children })
      }
    } else if (canAccess(item, hasPermission)) {
      result.push(item)
    }
  }
  return result
}

export interface PortalModule {
  key: string
  menuId?: number
  routeName: string
  linkType: 'internal' | 'external'
  externalUrl?: string
  openMode: 'iframe' | 'new_tab'
  title: string
  desc: string
  group?: string
  icon: MenuIconKey
}

function toPortalModule(leaf: MenuLeaf, group?: string): PortalModule {
  return {
    key: menuLeafKey(leaf),
    menuId: leaf.id,
    routeName: leaf.routeName,
    linkType: isExternalLeaf(leaf) ? 'external' : 'internal',
    externalUrl: isExternalLeaf(leaf) ? leaf.externalUrl : undefined,
    openMode: leaf.openMode === 'new_tab' ? 'new_tab' : 'iframe',
    title: leaf.title,
    desc: leaf.desc ?? '',
    ...(group ? { group } : {}),
    icon: leaf.icon,
  }
}

export function visiblePortalModules(
  source: readonly MenuItem[],
  hasPermission: (code: string) => boolean,
): PortalModule[] {
  const result: PortalModule[] = []
  for (const item of visibleMenuTree(source, hasPermission)) {
    if (isMenuGroup(item)) {
      for (const leaf of item.children) {
        if (leaf.showInPortal === false) continue
        result.push(toPortalModule(leaf, item.title))
      }
    } else if (item.showInPortal !== false) {
      result.push(toPortalModule(item))
    }
  }
  return result
}

interface LocatedLeaf {
  leaf: MenuLeaf
  group?: MenuGroup
}

function locateLeaf(source: readonly MenuItem[], menuKey?: string | null): LocatedLeaf | null {
  if (!menuKey) return null
  for (const item of source) {
    if (isMenuGroup(item)) {
      const leaf = item.children.find(child => menuLeafKey(child) === menuKey)
      if (leaf) return { leaf, group: item }
    } else if (menuLeafKey(item) === menuKey) {
      return { leaf: item }
    }
  }
  return null
}

export function findMenuLeafByKey(source: readonly MenuItem[], menuKey?: string | null): MenuLeaf | null {
  return locateLeaf(source, menuKey)?.leaf ?? null
}

export function findExternalLeafById(source: readonly MenuItem[], menuId: number): MenuLeaf | null {
  if (!Number.isInteger(menuId) || menuId <= 0) return null
  for (const item of source) {
    if (isMenuGroup(item)) {
      const leaf = item.children.find(child => isExternalLeaf(child) && child.id === menuId)
      if (leaf) return leaf
    } else if (isExternalLeaf(item) && item.id === menuId) {
      return item
    }
  }
  return null
}

export function menuContainsExternal(source: readonly MenuItem[], menuId: number): boolean {
  return findExternalLeafById(source, menuId) !== null
}

export interface MenuTrail {
  groupKey?: string
  group?: string
  title: string
}

export function menuTrailFor(
  routeName?: string | null,
  source: readonly MenuItem[] = MENU_TREE,
): MenuTrail | null {
  const located = locateLeaf(source, routeName)
  if (!located) return null
  return {
    groupKey: located.group?.key,
    group: located.group?.title,
    title: located.leaf.title,
  }
}

export function routePermission(
  routeName?: string | null,
  source: readonly MenuItem[] = MENU_TREE,
): string | undefined {
  return locateLeaf(source, routeName)?.leaf.permission
}

export function menuContainsRoute(
  source: readonly MenuItem[],
  routeName?: string | null,
): boolean {
  return !!routeName && locateLeaf(source, routeName) !== null
}

export function cachedRouteNamesOf(source: readonly MenuItem[]): string[] {
  const names: string[] = []
  const collect = (leaf: MenuLeaf) => {
    // 外链菜单由 PortalLayout 的常驻 iframe 容器保活，不进入路由组件 KeepAlive
    if (!isExternalLeaf(leaf) && leaf.cacheEnabled && leaf.routeName) names.push(leaf.routeName)
  }
  for (const item of source) {
    if (isMenuGroup(item)) {
      item.children.forEach(collect)
    } else {
      collect(item)
    }
  }
  return names
}
