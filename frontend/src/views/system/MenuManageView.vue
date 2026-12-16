<script setup lang="ts">
import { computed, h, onBeforeUnmount, onMounted, reactive, ref, watch, type Component, type VNode } from 'vue'
import {
  NAlert,
  NButton,
  NCard,
  NDataTable,
  NDrawer,
  NDrawerContent,
  NForm,
  NFormItem,
  NIcon,
  NInput,
  NInputNumber,
  NRadioButton,
  NRadioGroup,
  NSelect,
  NSpace,
  NSwitch,
  NTag,
  useDialog,
  useMessage,
  type DataTableColumns,
  type SelectOption,
} from 'naive-ui'
import {
  AddCircleOutline,
  AddOutline,
  AppsOutline,
  CloseOutline,
  CreateOutline,
  EyeOutline,
  LayersOutline,
  ListOutline,
  OptionsOutline,
  PlayCircleOutline,
  RefreshOutline,
  SaveOutline,
  SearchOutline,
  ShieldCheckmarkOutline,
  TrashOutline,
  WarningOutline,
} from '@vicons/ionicons5'
import PageHeader from '../../layouts/PageHeader.vue'
import {
  menuApi,
  type MenuAccessMode,
  type MenuLinkType,
  type MenuNode,
  type MenuNodeType,
  type MenuOpenMode,
  type MenuPermissionOption,
  type MenuSavePayload,
} from '../../api/menu'
import {
  MENU_ICON_OPTIONS,
  PAGE_CATALOG,
  findPageResource,
  menuIcon,
  normalizeMenuIcon,
  type MenuIconKey,
} from '../../config/menu'
import { useMenuStore } from '../../stores/menu'
import { isHttpExternalUrl } from '../../utils/externalLink'

type MenuTableRow = Omit<MenuNode, 'children'> & { children?: MenuTableRow[] }

interface MenuForm {
  nodeType: MenuNodeType
  title: string
  parentId: number | null
  routeName: string | null
  linkType: MenuLinkType
  externalUrl: string
  openMode: MenuOpenMode
  icon: MenuIconKey
  permissionCode: string | null
  description: string
  sort: number | null
  showInPortal: boolean
  cacheEnabled: boolean
  accessMode: MenuAccessMode
  enabled: boolean
}

const message = useMessage()
const dialog = useDialog()
const menuStore = useMenuStore()

const nodes = ref<MenuNode[]>([])
const expandedRowKeys = ref<number[]>([])
const knownGroupIds = new Set<number>()
const permissionOptions = ref<MenuPermissionOption[]>([])
const loading = ref(false)
const loadError = ref('')
const saving = ref(false)
const statusBusyId = ref<number | null>(null)
const drawerVisible = ref(false)
const editingId = ref<number | null>(null)
const formError = ref('')
const keyword = ref('')
const typeFilter = ref<'all' | MenuNodeType>('all')
const statusFilter = ref<'all' | 'enabled' | 'disabled'>('all')
const compact = ref(false)
let narrowQuery: MediaQueryList | null = null

const form = reactive<MenuForm>({
  nodeType: 'leaf',
  title: '',
  parentId: null,
  routeName: null,
  linkType: 'internal',
  externalUrl: '',
  openMode: 'iframe',
  icon: 'grid',
  permissionCode: null,
  description: '',
  sort: 10,
  showInPortal: true,
  cacheEnabled: false,
  accessMode: 'permission',
  enabled: true,
})

function toRow(node: MenuNode): MenuTableRow {
  const { children, ...rest } = node
  const list = children ?? []
  return list.length ? { ...rest, children: list.map(toRow) } : { ...rest }
}

const filteredNodes = computed<MenuNode[]>(() => {
  const kw = keyword.value.trim().toLowerCase()
  const type = typeFilter.value
  const status = statusFilter.value
  const statusMatches = (node: MenuNode) =>
    status === 'all' || (status === 'enabled' ? node.status === 0 : node.status === 1)
  const keywordMatches = (node: MenuNode) => {
    if (!kw) return true
    return [
      node.title,
      node.routeName ?? '',
      node.externalUrl ?? '',
      node.permissionCode ?? '',
      node.description ?? '',
    ]
      .join(' ')
      .toLowerCase()
      .includes(kw)
  }
  const walk = (list: MenuNode[]): MenuNode[] => {
    const result: MenuNode[] = []
    for (const node of list) {
      if (node.nodeType === 'group') {
        if (!statusMatches(node)) continue
        const selfMatched = keywordMatches(node)
        const children = walkChildren(node.children ?? [], selfMatched ? '' : kw, type, statusMatches)
        if (!selfMatched && !children.length) continue
        result.push({ ...node, children: type === 'group' ? [] : children })
      } else {
        if (type === 'group' || !statusMatches(node) || !keywordMatches(node)) continue
        result.push(node)
      }
    }
    return result
  }
  const walkChildren = (
    list: MenuNode[],
    childKeyword: string,
    currentType: typeof type,
    matchStatus: (node: MenuNode) => boolean,
  ): MenuNode[] => {
    if (currentType === 'group') return []
    return list.filter(node => {
      if (!matchStatus(node)) return false
      if (!childKeyword) return true
      return [
        node.title,
        node.routeName ?? '',
        node.externalUrl ?? '',
        node.permissionCode ?? '',
        node.description ?? '',
      ]
        .join(' ')
        .toLowerCase()
        .includes(childKeyword)
    })
  }
  return walk(nodes.value)
})

const tableData = computed<MenuTableRow[]>(() => filteredNodes.value.map(toRow))

const allNodes = computed<MenuNode[]>(() => {
  const list: MenuNode[] = []
  const walk = (items: MenuNode[]) => {
    for (const item of items) {
      list.push(item)
      walk(item.children ?? [])
    }
  }
  walk(nodes.value)
  return list
})

const stats = computed(() => {
  const list = allNodes.value
  return {
    total: list.length,
    group: list.filter(node => node.nodeType === 'group').length,
    leaf: list.filter(node => node.nodeType === 'leaf').length,
    enabled: list.filter(node => node.status === 0).length,
    disabled: list.filter(node => node.status === 1).length,
    portal: list.filter(node => node.nodeType === 'leaf' && node.showInPortal && node.routeName !== 'portal').length,
    core: list.filter(node => node.core).length,
  }
})

const displayedCount = computed(() => {
  let count = 0
  const walk = (items: MenuTableRow[]) => {
    for (const item of items) {
      count += 1
      walk(item.children ?? [])
    }
  }
  walk(tableData.value)
  return count
})

const filtersActive = computed(
  () => keyword.value.trim().length > 0 || typeFilter.value !== 'all' || statusFilter.value !== 'all',
)

/** 筛选结果中所有目录默认展开，避免命中的子菜单被折叠隐藏 */
function visibleGroupIds(list: MenuTableRow[]): number[] {
  const ids: number[] = []
  const walk = (items: MenuTableRow[]) => {
    for (const item of items) {
      if (item.nodeType === 'group') ids.push(item.id)
      walk(item.children ?? [])
    }
  }
  walk(list)
  return ids
}

watch([keyword, typeFilter, statusFilter], () => {
  const ids = visibleGroupIds(tableData.value)
  expandedRowKeys.value = [...new Set([...expandedRowKeys.value, ...ids])].sort((a, b) => a - b)
})

function resetFilters() {
  keyword.value = ''
  typeFilter.value = 'all'
  statusFilter.value = 'all'
}

const typeFilterOptions: SelectOption[] = [
  { label: '全部类型', value: 'all' },
  { label: '目录', value: 'group' },
  { label: '页面', value: 'leaf' },
]

const statusFilterOptions: SelectOption[] = [
  { label: '全部状态', value: 'all' },
  { label: '已启用', value: 'enabled' },
  { label: '已停用', value: 'disabled' },
]

function findNode(list: MenuNode[], id: number): MenuNode | null {
  for (const node of list) {
    if (node.id === id) return node
    const found = findNode(node.children ?? [], id)
    if (found) return found
  }
  return null
}

const editingNode = computed<MenuNode | null>(() =>
  editingId.value == null ? null : findNode(nodes.value, editingId.value),
)

const typeLocked = computed(() => editingId.value !== null)
const coreGroup = computed(
  () => editingNode.value?.nodeType === 'group' && editingNode.value.core,
)
const routeLocked = computed(
  () => editingNode.value?.nodeType === 'leaf' && editingNode.value.core,
)
const isExternalForm = computed(
  () => form.nodeType === 'leaf' && form.linkType === 'external',
)
const isPortalForm = computed(
  () => form.nodeType === 'leaf' && !isExternalForm.value && form.routeName === 'portal',
)
const statusLocked = computed(() => {
  if (coreGroup.value) return true
  if (form.nodeType !== 'leaf') return false
  if (routeLocked.value) return true
  return findPageResource(form.routeName)?.core === true
})

const publicBlockedReason = computed(() => {
  if (form.nodeType !== 'leaf' || isPortalForm.value || isExternalForm.value) return ''
  const page = findPageResource(form.routeName)
  if (
    form.routeName?.startsWith('system-') ||
    form.permissionCode?.startsWith('system:') ||
    page?.core === true
  ) {
    return '系统管理或核心菜单不允许设为公开'
  }
  return ''
})

const accessModeLocked = computed(
  () => form.nodeType === 'leaf' && (isPortalForm.value || Boolean(publicBlockedReason.value)),
)

const accessModeHint = computed(() => {
  if (form.nodeType !== 'leaf') return ''
  if (isPortalForm.value) return '门户首页固定为登录可见，所有登录用户均可访问'
  if (publicBlockedReason.value) return publicBlockedReason.value
  if (form.accessMode === 'public') {
    if (isExternalForm.value) return '所有登录用户均可在侧边栏与门户中看到该外链看板'
    const codeHint = form.permissionCode ? `页面查看权限码 ${form.permissionCode} 将自动授予所有登录用户；` : ''
    return `${codeHint}导出、通知等操作权限仍需在「权限分配」中单独授权`
  }
  if (isExternalForm.value) {
    return '自动生成独立权限码，需在「权限分配」中为人员勾选授权后才可见'
  }
  return '需在「权限分配」中为人员勾选对应权限码后才可见'
})

const drawerTitle = computed(() => {
  if (editingId.value != null) {
    if (form.nodeType === 'group') return '编辑目录'
    return isExternalForm.value ? '编辑外链菜单' : '编辑页面菜单'
  }
  if (form.nodeType === 'group') return '新增目录'
  return form.parentId != null ? '新增子菜单' : '新增页面菜单'
})

const statusHint = computed(() => {
  if (coreGroup.value) return '该目录包含核心菜单，不能停用'
  if (statusLocked.value) return '核心菜单不允许停用'
  if (isExternalForm.value) {
    return '停用后菜单隐藏，直接访问该外链菜单将返回 403；停用目录会同步隐藏其下所有页面'
  }
  return '停用后菜单隐藏，直接访问对应路由将返回 403；停用目录会同步隐藏其下所有页面'
})

const parentGroupOptions = computed<SelectOption[]>(() => [
  { label: '顶层（直接显示在侧边栏）', value: 0 },
  ...nodes.value
    .filter(node => node.nodeType === 'group')
    .map(group => ({
      label: group.status === 1 ? `${group.title}（已停用）` : group.title,
      value: group.id,
    })),
])

const parentSelectValue = computed<number>({
  get: () => form.parentId ?? 0,
  set: (value) => {
    form.parentId = value === 0 ? null : value
  },
})

const usedRouteOwners = computed(() => {
  const owners = new Map<string, number>()
  const walk = (list: MenuNode[]) => {
    for (const node of list) {
      if (node.nodeType === 'leaf' && node.routeName) {
        owners.set(node.routeName, node.id)
      }
      walk(node.children ?? [])
    }
  }
  walk(nodes.value)
  return owners
})

const pageOptions = computed<SelectOption[]>(() =>
  PAGE_CATALOG.map(page => {
    const ownerId = usedRouteOwners.value.get(page.routeName)
    const disabled = ownerId !== undefined && ownerId !== editingId.value
    return {
      label: `${page.title}（${page.routeName}）${disabled ? ' · 已被占用' : ''}`,
      value: page.routeName,
      disabled,
    }
  }),
)

const iconOptions: SelectOption[] = MENU_ICON_OPTIONS.map(item => ({
  label: item.label,
  value: item.value,
}))

const permissionSelectOptions = computed<SelectOption[]>(() => {
  const options: SelectOption[] = permissionOptions.value.map(item => ({
    label:
      item.status === 0
        ? `${item.name}（${item.code}）`
        : `${item.name}（${item.code}）· 已停用`,
    value: item.code,
  }))
  if (form.permissionCode && !options.some(option => option.value === form.permissionCode)) {
    options.unshift({ label: form.permissionCode, value: form.permissionCode })
  }
  return options
})

function renderIconLabel(option: SelectOption): VNode {
  return h('span', { style: 'display: inline-flex; align-items: center; gap: 8px;' }, [
    h(NIcon, { size: 16 }, { default: () => h(menuIcon(String(option.value))) }),
    h('span', null, String(option.label ?? '')),
  ])
}

function filterVNodes(list: Array<VNode | null>): VNode[] {
  return list.filter((item): item is VNode => item !== null)
}

function actionButton(
  label: string,
  icon: Component,
  options: { error?: boolean; disabled?: boolean; onClick: () => void },
) {
  const compactMode = compact.value
  return h(NButton, {
    size: compactMode ? 'small' : 'tiny',
    secondary: true,
    type: options.error ? 'error' : 'default',
    disabled: options.disabled,
    title: label,
    'aria-label': label,
    style: compactMode ? { width: '28px', padding: '0' } : undefined,
    onClick: options.onClick,
  }, {
    icon: () => h(NIcon, { size: compactMode ? 16 : 14 }, { default: () => h(icon) }),
    ...(compactMode ? {} : { default: () => label }),
  })
}

const columns = computed<DataTableColumns<MenuTableRow>>(() => {
  const compactMode = compact.value
  return [
    {
      title: '菜单名称',
      key: 'title',
      width: compactMode ? 172 : 250,
      fixed: 'left',
      render: row =>
        h('div', { class: 'menu-name-cell' }, filterVNodes([
          h(NIcon, { size: 17, class: 'menu-name-icon' }, { default: () => h(menuIcon(row.icon)) }),
          h('span', { class: 'menu-name-text' }, row.title),
          compactMode
            ? null
            : h(NTag, {
                size: 'small',
                bordered: false,
                type:
                  row.nodeType === 'group'
                    ? 'default'
                    : row.linkType === 'external'
                      ? 'warning'
                      : 'info',
              }, {
                default: () =>
                  row.nodeType === 'group'
                    ? '目录'
                    : row.linkType === 'external'
                      ? '外链'
                      : '页面',
              }),
          row.core
            ? h(NTag, { size: 'small', bordered: false, type: 'warning' }, { default: () => '核心' })
            : null,
          row.status === 1
            ? h(NTag, { size: 'small', bordered: false, type: 'error' }, { default: () => '已停用' })
            : null,
        ])),
    },
    {
      title: '绑定页面',
      key: 'routeName',
      width: compactMode ? 140 : 150,
      render: row =>
        row.nodeType === 'leaf' && row.linkType === 'external'
          ? h('div', { class: 'menu-external-cell', title: row.externalUrl ?? '' }, filterVNodes([
              h('code', { class: 'menu-code menu-url-code' }, row.externalUrl || '-'),
              h(NTag, {
                size: 'small',
                bordered: false,
                type: row.openMode === 'new_tab' ? 'warning' : 'info',
              }, { default: () => (row.openMode === 'new_tab' ? '新窗口' : '内嵌') }),
            ]))
          : row.routeName
            ? h('code', { class: 'menu-code' }, row.routeName)
            : h('span', { class: 'menu-muted' }, '-'),
    },
    {
      title: '访问方式',
      key: 'accessMode',
      width: compactMode ? 96 : 190,
      render: row => {
        if (row.nodeType === 'group') return h('span', { class: 'menu-muted' }, '-')
        const isPublic = row.accessMode === 'public'
        return h('div', { class: 'menu-access-cell' }, filterVNodes([
          h(NTag, {
            size: 'small',
            bordered: false,
            type: isPublic ? 'info' : 'warning',
          }, { default: () => (isPublic ? '登录可见' : '需要授权') }),
          !isPublic && row.permissionCode && !compactMode
            ? h('code', { class: 'menu-code' }, row.permissionCode)
            : null,
        ]))
      },
    },
    {
      title: '排序值',
      key: 'sort',
      width: compactMode ? 70 : 78,
      align: 'center',
      render: row => h('span', { class: 'menu-sort' }, String(row.sort)),
    },
    {
      title: '门户展示',
      key: 'showInPortal',
      width: compactMode ? 78 : 86,
      align: 'center',
      render: row =>
        row.nodeType === 'group'
          ? h('span', { class: 'menu-muted' }, '-')
          : h(NTag, {
              size: 'small',
              bordered: false,
              type: row.showInPortal ? 'success' : 'default',
            }, { default: () => (row.showInPortal ? '展示' : '隐藏') }),
    },
    {
      title: '页面缓存',
      key: 'cacheEnabled',
      width: compactMode ? 78 : 90,
      align: 'center',
      render: row =>
        row.nodeType === 'group' || (row.linkType === 'external' && row.openMode === 'new_tab')
          ? h('span', { class: 'menu-muted' }, '-')
          : h(NTag, {
              size: 'small',
              bordered: false,
              type: row.cacheEnabled ? 'success' : 'default',
            }, { default: () => (row.cacheEnabled ? '缓存' : '不缓存') }),
    },
    {
      title: '启用',
      key: 'status',
      width: compactMode ? 68 : 76,
      align: 'center',
      render: row =>
        h(NSwitch, {
          value: row.status === 0,
          size: 'small',
          loading: statusBusyId.value === row.id,
          disabled: row.core || statusBusyId.value === row.id,
          'onUpdate:value': (value: boolean) => {
            void toggleEnabled(row, value)
          },
        }),
    },
    {
      title: '操作',
      key: 'actions',
      width: compactMode ? 118 : 248,
      fixed: 'right',
      render: row =>
        h('div', { class: 'menu-actions' }, filterVNodes([
          actionButton('编辑', CreateOutline, { onClick: () => openEdit(row) }),
          row.nodeType === 'group'
            ? actionButton('新增子菜单', AddCircleOutline, { onClick: () => openCreateChild(row) })
            : null,
          actionButton('删除', TrashOutline, {
            error: true,
            disabled: row.core,
            onClick: () => confirmDelete(row),
          }),
        ])),
    },
  ]
})

const scrollX = computed(() => (compact.value ? 920 : 1180))

function updateCompact() {
  compact.value = narrowQuery?.matches ?? false
}

async function loadTree() {
  loading.value = true
  loadError.value = ''
  try {
    nodes.value = await menuApi.tree()
    syncExpandedKeys()
  } catch (error) {
    nodes.value = []
    expandedRowKeys.value = []
    knownGroupIds.clear()
    loadError.value = error instanceof Error ? error.message : '菜单加载失败'
  } finally {
    loading.value = false
  }
}

/** 异步加载后 default-expand-all 不生效：仅自动展开新出现的目录，保留用户手动折叠状态 */
function syncExpandedKeys() {
  const groupIds = nodes.value
    .filter(node => node.nodeType === 'group')
    .map(node => node.id)
  const groupSet = new Set(groupIds)
  const next = expandedRowKeys.value.filter(id => groupSet.has(id))
  for (const id of groupIds) {
    if (!knownGroupIds.has(id)) next.push(id)
  }
  for (const id of [...knownGroupIds]) {
    if (!groupSet.has(id)) knownGroupIds.delete(id)
  }
  for (const id of groupIds) knownGroupIds.add(id)
  expandedRowKeys.value = [...new Set(next)].sort((a, b) => a - b)
}

function onExpandedChange(keys: Array<string | number>) {
  expandedRowKeys.value = keys.map(Number)
}

async function loadPermissionOptions() {
  try {
    permissionOptions.value = await menuApi.permissionOptions()
  } catch {
    permissionOptions.value = []
  }
}

async function refreshMenus() {
  await loadTree()
  await menuStore.load(true)
}

function nextSort(parentId: number | null, nodeType: MenuNodeType): number {
  const siblings =
    nodeType === 'group' || parentId == null
      ? nodes.value
      : (findNode(nodes.value, parentId)?.children ?? [])
  const max = siblings.reduce((acc, item) => Math.max(acc, item.sort), 0)
  return Math.min(9999, max + 10)
}

function openCreate(nodeType: MenuNodeType = 'leaf', parentId: number | null = null) {
  editingId.value = null
  formError.value = ''
  Object.assign(form, {
    nodeType,
    title: '',
    parentId: nodeType === 'group' ? null : parentId,
    routeName: null,
    linkType: 'internal',
    externalUrl: '',
    openMode: 'iframe',
    icon: nodeType === 'group' ? 'folder' : 'grid',
    permissionCode: null,
    description: '',
    sort: nextSort(nodeType === 'group' ? null : parentId, nodeType),
    showInPortal: nodeType === 'leaf',
    cacheEnabled: false,
    accessMode: 'permission',
    enabled: true,
  })
  drawerVisible.value = true
}

function openCreateChild(group: MenuTableRow) {
  openCreate('leaf', group.id)
}

function openEdit(row: MenuTableRow) {
  editingId.value = row.id
  formError.value = ''
  Object.assign(form, {
    nodeType: row.nodeType,
    title: row.title,
    parentId: row.nodeType === 'group' ? null : row.parentId,
    routeName: row.routeName,
    linkType: row.linkType === 'external' ? 'external' : 'internal',
    externalUrl: row.externalUrl ?? '',
    openMode: row.openMode === 'new_tab' ? 'new_tab' : 'iframe',
    icon: normalizeMenuIcon(row.icon),
    permissionCode: row.permissionCode,
    description: row.description ?? '',
    sort: row.sort,
    showInPortal: row.showInPortal,
    cacheEnabled: row.cacheEnabled,
    accessMode: row.nodeType === 'group' || row.accessMode !== 'public' ? 'permission' : 'public',
    enabled: row.status === 0,
  })
  if (isPortalForm.value) form.accessMode = 'public'
  drawerVisible.value = true
}

function onNodeTypeChange(value: string | number) {
  const next: MenuNodeType = value === 'group' ? 'group' : 'leaf'
  form.nodeType = next
  formError.value = ''
  if (next === 'group') {
    form.parentId = null
    form.routeName = null
    form.linkType = 'internal'
    form.externalUrl = ''
    form.openMode = 'iframe'
    form.permissionCode = null
    form.description = ''
    form.showInPortal = false
    form.cacheEnabled = false
    form.accessMode = 'permission'
    if (form.icon === 'grid') form.icon = 'folder'
  } else {
    form.linkType = 'internal'
    form.externalUrl = ''
    form.openMode = 'iframe'
    form.showInPortal = true
    form.accessMode = 'permission'
    form.enabled = true
    if (form.icon === 'folder') form.icon = 'grid'
  }
}

function onLinkTypeChange(value: string | number) {
  const next: MenuLinkType = value === 'external' ? 'external' : 'internal'
  form.linkType = next
  formError.value = ''
  if (next === 'external') {
    form.routeName = null
    form.permissionCode = null
    form.accessMode = 'permission'
    form.cacheEnabled = false
  } else {
    form.externalUrl = ''
    form.openMode = 'iframe'
    form.accessMode = 'permission'
    form.cacheEnabled = false
  }
}

function onAccessModeChange(value: string | number) {
  form.accessMode = value === 'public' ? 'public' : 'permission'
  formError.value = ''
}

function onOpenModeChange(value: string | number) {
  form.openMode = value === 'new_tab' ? 'new_tab' : 'iframe'
  if (form.openMode === 'new_tab') form.cacheEnabled = false
  formError.value = ''
}

function onPageChange(value: string | null) {
  form.routeName = value
  formError.value = ''
  const page = findPageResource(value)
  if (!page) return
  form.title = page.title
  form.icon = page.icon
  form.permissionCode = page.permission ?? null
  form.description = page.desc
  if (page.routeName === 'portal') {
    form.parentId = null
    form.permissionCode = null
    form.showInPortal = false
    form.cacheEnabled = false
    form.accessMode = 'public'
  } else if (
    page.core ||
    page.routeName.startsWith('system-') ||
    (page.permission ?? '').startsWith('system:')
  ) {
    form.accessMode = 'permission'
  }
  if (page.core) {
    form.enabled = true
  }
}

function closeDrawer() {
  if (saving.value) return
  drawerVisible.value = false
}

async function save() {
  if (saving.value) return
  const title = form.title.trim()
  if (!title) {
    formError.value = '请输入菜单名称'
    return
  }
  if (title.length > 100) {
    formError.value = '菜单名称不能超过 100 个字符'
    return
  }
  const external = isExternalForm.value
  let externalUrl = ''
  if (form.nodeType === 'leaf') {
    if (external) {
      externalUrl = form.externalUrl.trim()
      if (!externalUrl) {
        formError.value = '请输入外链地址'
        return
      }
      if (externalUrl.length > 1000) {
        formError.value = '外链地址不能超过 1000 个字符'
        return
      }
      if (/[\u0000-\u001f\u007f\s]/.test(externalUrl) || !isHttpExternalUrl(externalUrl)) {
        formError.value = '外链地址需为有效的 http/https 地址'
        return
      }
    } else if (!form.routeName) {
      formError.value = '请选择绑定页面'
      return
    }
  }
  if (form.sort == null || !Number.isInteger(form.sort) || form.sort < 0 || form.sort > 9999) {
    formError.value = '排序值需为 0-9999 的整数'
    return
  }
  if (isPortalForm.value && form.permissionCode) {
    formError.value = '门户首页不允许设置访问权限'
    return
  }
  if (form.nodeType === 'leaf' && form.accessMode === 'public' && publicBlockedReason.value) {
    formError.value = publicBlockedReason.value
    return
  }
  if (
    form.nodeType === 'leaf' &&
    !external &&
    !isPortalForm.value &&
    form.accessMode === 'permission' &&
    !form.permissionCode
  ) {
    formError.value = '需要授权访问的页面必须选择访问权限码'
    return
  }
  if (form.nodeType === 'leaf' && !external && form.routeName) {
    const ownerId = usedRouteOwners.value.get(form.routeName)
    if (ownerId !== undefined && ownerId !== editingId.value) {
      formError.value = '该页面已绑定到其他菜单'
      return
    }
  }

  const payload: MenuSavePayload =
    form.nodeType === 'group'
      ? {
          parentId: null,
          nodeType: 'group',
          title,
          routeName: null,
          linkType: 'internal',
          externalUrl: null,
          openMode: 'iframe',
          icon: form.icon,
          permissionCode: null,
          accessMode: 'permission',
          description: null,
          sort: form.sort,
          showInPortal: false,
          cacheEnabled: false,
          status: form.enabled ? 0 : 1,
        }
      : {
          parentId: isPortalForm.value ? null : form.parentId,
          nodeType: 'leaf',
          title,
          routeName: external ? null : form.routeName,
          linkType: external ? 'external' : 'internal',
          externalUrl: external ? externalUrl : null,
          openMode: external ? form.openMode : 'iframe',
          icon: form.icon,
          permissionCode: isPortalForm.value || external ? null : form.permissionCode || null,
          accessMode: isPortalForm.value ? 'public' : form.accessMode,
          description: form.description.trim() || null,
          sort: form.sort,
          showInPortal: isPortalForm.value ? false : form.showInPortal,
          cacheEnabled: isPortalForm.value
            ? false
            : external
              ? form.openMode === 'iframe' && form.cacheEnabled
              : form.cacheEnabled,
          status: form.enabled ? 0 : 1,
        }

  saving.value = true
  formError.value = ''
  try {
    if (editingId.value == null) {
      await menuApi.create(payload)
      message.success('菜单已创建')
    } else {
      await menuApi.update(editingId.value, payload)
      message.success('菜单已保存')
    }
    drawerVisible.value = false
    await refreshMenus()
  } catch (error) {
    const text = error instanceof Error ? error.message : '保存失败，请稍后重试'
    formError.value = text
    message.error(text)
  } finally {
    saving.value = false
  }
}

async function toggleEnabled(row: MenuTableRow, enabled: boolean) {
  if (row.core) {
    message.warning('核心菜单不允许停用')
    return
  }
  if (statusBusyId.value != null) return
  statusBusyId.value = row.id
  const external = row.nodeType === 'leaf' && row.linkType === 'external'
  const payload: MenuSavePayload = {
    parentId: row.nodeType === 'group' ? null : row.parentId,
    nodeType: row.nodeType,
    title: row.title,
    routeName: external ? null : row.routeName,
    linkType: external ? 'external' : 'internal',
    externalUrl: external ? (row.externalUrl ?? null) : null,
    openMode: external && row.openMode === 'new_tab' ? 'new_tab' : 'iframe',
    icon: row.icon,
    permissionCode: external ? null : row.permissionCode,
    accessMode: row.nodeType === 'group' || row.accessMode !== 'public' ? 'permission' : 'public',
    description: row.description,
    sort: row.sort,
    showInPortal: row.showInPortal,
    cacheEnabled: external
      ? row.openMode === 'iframe' && row.cacheEnabled
      : row.cacheEnabled,
    status: enabled ? 0 : 1,
  }
  try {
    await menuApi.update(row.id, payload)
    message.success(
      enabled
        ? '菜单已启用'
        : row.nodeType === 'group'
          ? '目录已停用，其下页面同步隐藏'
          : '菜单已停用',
    )
    await refreshMenus()
  } catch (error) {
    message.error(error instanceof Error ? error.message : '状态更新失败，请稍后重试')
  } finally {
    statusBusyId.value = null
  }
}

function confirmDelete(row: MenuTableRow) {
  if (row.core) {
    message.warning('核心菜单不允许删除')
    return
  }
  if (row.nodeType === 'group' && row.children?.length) {
    message.warning('请先移除目录下的菜单后再删除')
    return
  }
  dialog.warning({
    title: '删除菜单',
    content:
      row.nodeType === 'leaf'
        ? row.linkType === 'external'
          ? `确认删除外链菜单「${row.title}」？删除后直接访问该外链菜单将返回 403。`
          : `确认删除「${row.title}」？删除后直接访问该页面将返回 403。`
        : `确认删除目录「${row.title}」？`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: async () => {
      try {
        await menuApi.remove(row.id)
        message.success('菜单已删除')
        await refreshMenus()
      } catch (error) {
        message.error(error instanceof Error ? error.message : '删除失败，请稍后重试')
      }
    },
  })
}

function rowKey(row: MenuTableRow) {
  return row.id
}

onMounted(() => {
  narrowQuery = window.matchMedia('(max-width: 1000px)')
  updateCompact()
  narrowQuery.addEventListener('change', updateCompact)
  void Promise.all([loadTree(), loadPermissionOptions()])
})

onBeforeUnmount(() => {
  narrowQuery?.removeEventListener('change', updateCompact)
})
</script>

<template>
  <div class="menu-page">
    <PageHeader
      title="菜单管理"
      subtitle="可视化配置侧边栏与门户菜单：支持站内页面与外链看板、登录可见/需要授权、所属目录、排序值、启停状态与页面缓存策略"
    />
    <main class="menu-body">
      <div class="menu-shell">
        <section class="menu-overview" aria-label="菜单概览">
          <div class="overview-card overview-card-accent">
            <div class="overview-icon">
              <n-icon :size="20"><LayersOutline /></n-icon>
            </div>
            <div class="overview-main">
              <div class="overview-label">菜单节点</div>
              <div class="overview-value">{{ stats.total }}</div>
              <div class="overview-foot">目录 {{ stats.group }} · 页面 {{ stats.leaf }}</div>
            </div>
          </div>
          <div class="overview-card overview-card-ok">
            <div class="overview-icon">
              <n-icon :size="20"><PlayCircleOutline /></n-icon>
            </div>
            <div class="overview-main">
              <div class="overview-label">启用中</div>
              <div class="overview-value">{{ stats.enabled }}</div>
              <div class="overview-foot">
                {{ stats.disabled ? `另有 ${stats.disabled} 个已停用` : '全部节点已启用' }}
              </div>
            </div>
          </div>
          <div class="overview-card overview-card-violet">
            <div class="overview-icon">
              <n-icon :size="20"><AppsOutline /></n-icon>
            </div>
            <div class="overview-main">
              <div class="overview-label">门户展示</div>
              <div class="overview-value">{{ stats.portal }}</div>
              <div class="overview-foot">门户首页卡片</div>
            </div>
          </div>
          <div class="overview-card overview-card-warn">
            <div class="overview-icon">
              <n-icon :size="20"><ShieldCheckmarkOutline /></n-icon>
            </div>
            <div class="overview-main">
              <div class="overview-label">核心保护</div>
              <div class="overview-value">{{ stats.core }}</div>
              <div class="overview-foot">不可停用或删除的节点</div>
            </div>
          </div>
        </section>

        <n-card class="menu-card">
          <template #header>
            <div class="menu-card-title">
              <span class="menu-card-heading">
                <n-icon :size="18" class="menu-card-heading-icon"><ListOutline /></n-icon>
                <span>菜单结构</span>
              </span>
              <span class="menu-card-count">目录 + 页面两级结构，调整后侧边栏与门户立即同步</span>
            </div>
          </template>
          <template #header-extra>
            <n-space :size="8">
              <n-button secondary :loading="loading" @click="loadTree">
                <template #icon>
                  <n-icon><RefreshOutline /></n-icon>
                </template>
                刷新
              </n-button>
              <n-button type="primary" @click="openCreate('leaf', null)">
                <template #icon>
                  <n-icon><AddOutline /></n-icon>
                </template>
                新增顶层菜单
              </n-button>
            </n-space>
          </template>

          <div class="menu-toolbar">
            <n-input
              v-model:value="keyword"
              clearable
              class="menu-search"
              placeholder="搜索菜单名称 / 绑定页面 / 外链地址 / 权限码"
            >
              <template #prefix>
                <n-icon><SearchOutline /></n-icon>
              </template>
            </n-input>
            <n-select v-model:value="typeFilter" :options="typeFilterOptions" class="menu-filter" />
            <n-select v-model:value="statusFilter" :options="statusFilterOptions" class="menu-filter" />
            <n-button v-if="filtersActive" secondary @click="resetFilters">
              <template #icon>
                <n-icon><CloseOutline /></n-icon>
              </template>
              清空筛选
            </n-button>
          </div>

          <div class="menu-result-bar">
            <span v-if="filtersActive">
              筛选结果 <strong>{{ displayedCount }}</strong> / {{ stats.total }} 个节点
            </span>
            <span v-else>
              共 <strong>{{ stats.total }}</strong> 个节点 · 目录按排序值组合页面，同级按排序值从小到大展示
            </span>
          </div>

          <n-alert v-if="loadError" type="error" :show-icon="false" class="menu-error">
            <div class="menu-error-title">菜单加载失败：{{ loadError }}</div>
            <div class="menu-error-desc">
              请确认已按 docs/升级部署说明.md 执行全部数据库迁移脚本后点击「刷新」重试。
            </div>
            <n-button size="small" secondary class="menu-error-retry" @click="loadTree">
              <template #icon>
                <n-icon><RefreshOutline /></n-icon>
              </template>
              重新加载
            </n-button>
          </n-alert>

          <n-data-table
            :columns="columns"
            :data="tableData"
            :loading="loading"
            :row-key="rowKey"
            :bordered="false"
            :scroll-x="scrollX"
            :expanded-row-keys="expandedRowKeys"
            size="small"
            class="menu-table"
            @update:expanded-row-keys="onExpandedChange"
          >
            <template #empty>
              <span v-if="loadError">菜单数据暂不可用</span>
              <span v-else-if="filtersActive">没有符合筛选条件的菜单，试试清空筛选条件</span>
              <span v-else>还没有菜单配置，点击右上角「新增顶层菜单」开始配置</span>
            </template>
          </n-data-table>

          <div class="menu-guide">
            <div class="menu-guide-title">
              <n-icon :size="16"><ListOutline /></n-icon>
              <span>配置指南</span>
            </div>
            <div class="menu-guide-grid">
              <div class="menu-guide-item">
                <span class="menu-guide-icon menu-guide-icon-accent">
                  <n-icon :size="18"><OptionsOutline /></n-icon>
                </span>
                <div>
                  <div class="menu-guide-heading">排序与归属</div>
                  <p>在「编辑」中修改排序值数字即可调整同级顺序；页面菜单可切换所属目录或移回顶层。</p>
                </div>
              </div>
              <div class="menu-guide-item">
                <span class="menu-guide-icon menu-guide-icon-violet">
                  <n-icon :size="18"><EyeOutline /></n-icon>
                </span>
                <div>
                  <div class="menu-guide-heading">访问方式与权限</div>
                  <p>页面与外链菜单均可设为「登录可见」或「需要授权」：公开页面自动放行页面查看接口，导出、通知等操作权限仍需单独授权；需授权的外链自动生成独立权限码。核心与系统管理菜单不可设为公开。</p>
                </div>
              </div>
              <div class="menu-guide-item">
                <span class="menu-guide-icon menu-guide-icon-warn">
                  <n-icon :size="18"><WarningOutline /></n-icon>
                </span>
                <div>
                  <div class="menu-guide-heading">停用与核心保护</div>
                  <p>停用页面后直接访问路由返回 403，停用目录会级联隐藏子页面；核心菜单不可停用或删除。</p>
                </div>
              </div>
            </div>
          </div>
        </n-card>
      </div>
    </main>

    <n-drawer v-model:show="drawerVisible" width="min(480px, 100vw)" placement="right">
      <n-drawer-content :title="drawerTitle" closable :native-scrollbar="false" class="menu-drawer-content">
        <n-alert v-if="formError" type="error" :show-icon="false" class="menu-form-error">
          {{ formError }}
        </n-alert>
        <n-form label-placement="top" :show-feedback="false" class="menu-form">
          <n-form-item label="节点类型" required>
            <n-radio-group
              :value="form.nodeType"
              :disabled="typeLocked"
              @update:value="onNodeTypeChange"
            >
              <n-radio-button value="leaf">页面</n-radio-button>
              <n-radio-button value="group">目录</n-radio-button>
            </n-radio-group>
            <div class="form-hint">
              {{ typeLocked ? '节点类型创建后不可修改' : '目录用于分组，页面可绑定站内路由或外链看板；仅支持目录 + 页面两级结构' }}
            </div>
          </n-form-item>

          <n-form-item label="菜单名称" required>
            <n-input v-model:value="form.title" maxlength="100" placeholder="例如：工时分析" />
          </n-form-item>

          <template v-if="form.nodeType === 'leaf'">
            <n-form-item label="目标类型" required>
              <n-radio-group
                :value="form.linkType"
                :disabled="routeLocked"
                @update:value="onLinkTypeChange"
              >
                <n-radio-button value="internal">站内页面</n-radio-button>
                <n-radio-button value="external">外链看板</n-radio-button>
              </n-radio-group>
              <div class="form-hint">
                {{
                  routeLocked
                    ? '核心菜单不允许修改目标类型和绑定页面'
                    : '站内页面绑定系统内置路由；外链看板可嵌入历史 BI 看板等外部地址'
                }}
              </div>
            </n-form-item>

            <n-form-item label="所属目录">
              <n-select
                v-model:value="parentSelectValue"
                :options="parentGroupOptions"
                :disabled="isPortalForm"
                placeholder="选择所属目录"
              />
              <div class="form-hint">
                {{ isPortalForm ? '门户首页必须位于顶层' : '移动到其他目录或移回顶层，保存后立即生效' }}
              </div>
            </n-form-item>

            <n-form-item v-if="!isExternalForm" label="绑定页面" required>
              <n-select
                :value="form.routeName"
                :options="pageOptions"
                :disabled="routeLocked"
                filterable
                placeholder="选择已注册的前端页面"
                @update:value="onPageChange"
              />
              <div class="form-hint">
                {{ routeLocked ? '核心菜单不允许修改绑定页面' : '只能绑定前端路由中已注册的页面；选择后自动填入默认名称、图标与权限码' }}
              </div>
            </n-form-item>

            <n-form-item v-else label="外链地址" required>
              <n-input
                v-model:value="form.externalUrl"
                maxlength="1000"
                clearable
                placeholder="请输入 http 或 https 开头的看板地址"
              />
              <div class="form-hint">
                支持 http/https 地址；请确认对方看板允许 iframe 嵌入，且当前浏览器网络可访问该地址
              </div>
            </n-form-item>

            <n-form-item v-if="isExternalForm" label="打开方式" required>
              <n-radio-group :value="form.openMode" @update:value="onOpenModeChange">
                <n-radio-button value="iframe">页内内嵌</n-radio-button>
                <n-radio-button value="new_tab">新窗口打开</n-radio-button>
              </n-radio-group>
              <div class="form-hint">
                页内内嵌在系统内容区展示外链页面，可开启缓存保留切换状态；新窗口打开在新标签页访问，适合不允许 iframe 嵌入的看板
              </div>
            </n-form-item>
          </template>

          <n-form-item label="图标">
            <n-select
              v-model:value="form.icon"
              :options="iconOptions"
              :render-label="renderIconLabel"
            />
          </n-form-item>

          <template v-if="form.nodeType === 'leaf'">
            <n-form-item label="访问方式">
              <n-radio-group
                :value="form.accessMode"
                :disabled="accessModeLocked"
                @update:value="onAccessModeChange"
              >
                <n-radio-button value="public">登录可见</n-radio-button>
                <n-radio-button value="permission">需要授权</n-radio-button>
              </n-radio-group>
              <div class="form-hint">{{ accessModeHint }}</div>
            </n-form-item>

            <n-form-item
              v-if="!isExternalForm && form.accessMode === 'permission'"
              label="访问权限码"
              required
            >
              <n-select
                v-model:value="form.permissionCode"
                :options="permissionSelectOptions"
                :disabled="isPortalForm"
                filterable
                placeholder="请选择访问权限码"
              />
              <div class="form-hint">仅拥有该权限码的用户可见此菜单；授权在「权限分配」页完成</div>
            </n-form-item>

            <n-form-item label="描述">
              <n-input
                v-model:value="form.description"
                type="textarea"
                maxlength="255"
                :autosize="{ minRows: 2, maxRows: 4 }"
                placeholder="显示在门户首页卡片上的说明，如：历史经营看板"
              />
            </n-form-item>
          </template>

          <n-form-item label="排序值" required>
            <n-input-number
              v-model:value="form.sort"
              class="form-sort"
              :min="0"
              :max="9999"
              :step="10"
              :precision="0"
              placeholder="数字越小越靠前"
            />
            <div class="form-hint">同级菜单按排序值从小到大排列，修改该数字并保存即可调整顺序</div>
          </n-form-item>

          <template v-if="form.nodeType === 'leaf'">
            <n-form-item label="门户展示">
              <div class="form-switch-row">
                <n-switch v-model:value="form.showInPortal" :disabled="isPortalForm" />
                <span class="form-switch-hint">
                  {{ isPortalForm ? '门户首页本身不作为卡片展示' : '开启后同时显示在门户首页卡片区' }}
                </span>
              </div>
            </n-form-item>

            <n-form-item v-if="!isExternalForm" label="页面缓存">
              <div class="form-switch-row">
                <n-switch v-model:value="form.cacheEnabled" :disabled="isPortalForm" />
                <span class="form-switch-hint">
                  {{ isPortalForm ? '门户首页不参与页面缓存' : '开启后切换菜单保留筛选条件与已加载数据；需要更新时可点击顶部「刷新当前页」' }}
                </span>
              </div>
            </n-form-item>

            <n-form-item v-else label="页面缓存">
              <div class="form-switch-row">
                <n-switch v-model:value="form.cacheEnabled" :disabled="form.openMode === 'new_tab'" />
                <span class="form-switch-hint">
                  {{
                    form.openMode === 'new_tab'
                      ? '新窗口打开的外链不参与页面缓存'
                      : '开启后切换菜单保留 iframe 页面状态与已加载内容；需要更新时可点击顶部「刷新当前页」'
                  }}
                </span>
              </div>
            </n-form-item>
          </template>

          <n-form-item label="启用状态">
            <div class="form-switch-row">
              <n-switch v-model:value="form.enabled" :disabled="statusLocked" />
              <span class="form-switch-hint">{{ statusHint }}</span>
            </div>
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space justify="end">
            <n-button :disabled="saving" @click="closeDrawer">
              <template #icon>
                <n-icon><CloseOutline /></n-icon>
              </template>
              取消
            </n-button>
            <n-button type="primary" :loading="saving" @click="save">
              <template #icon>
                <n-icon><SaveOutline /></n-icon>
              </template>
              保存
            </n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>
  </div>
</template>

<style scoped>
.menu-page {
  min-height: calc(100vh - var(--topbar-height));
}

.menu-body {
  padding: 28px;
}

.menu-shell {
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-width: 1240px;
  margin: 0 auto;
}

.menu-overview {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.overview-card {
  position: relative;
  display: flex;
  align-items: flex-start;
  gap: 12px;
  min-width: 0;
  padding: 16px 18px;
  overflow: hidden;
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 12px;
  box-shadow: var(--shadow);
  transition: box-shadow 0.18s ease;
}

.overview-card::before {
  content: '';
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  width: 3px;
  background: var(--accent);
}

.overview-card:hover {
  box-shadow: var(--shadow-hover);
}

.overview-card-ok::before {
  background: var(--ok);
}

.overview-card-violet::before {
  background: var(--violet);
}

.overview-card-warn::before {
  background: var(--warn);
}

.overview-icon {
  flex: none;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border-radius: 10px;
  color: var(--accent);
  background: var(--accent-soft);
}

.overview-card-ok .overview-icon {
  color: var(--ok);
  background: var(--ok-soft);
}

.overview-card-violet .overview-icon {
  color: var(--violet);
  background: var(--violet-soft);
}

.overview-card-warn .overview-icon {
  color: var(--warn);
  background: var(--warn-soft);
}

.overview-main {
  min-width: 0;
  flex: 1;
}

.overview-label {
  font-size: 12px;
  color: var(--muted);
}

.overview-value {
  margin-top: 3px;
  font-size: 24px;
  font-weight: 650;
  line-height: 1.15;
  color: var(--accent);
  font-variant-numeric: tabular-nums;
}

.overview-card-ok .overview-value {
  color: var(--ok);
}

.overview-card-violet .overview-value {
  color: var(--violet);
}

.overview-card-warn .overview-value {
  color: var(--warn);
}

.overview-foot {
  margin-top: 4px;
  overflow: hidden;
  font-size: 12px;
  color: var(--muted);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.menu-card {
  border-radius: 14px;
}

.menu-card-title {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 6px 12px;
}

.menu-card-heading {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.menu-card-heading-icon {
  color: var(--accent);
}

.menu-card-count {
  font-size: 12px;
  font-weight: 400;
  color: var(--muted);
}

.menu-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.menu-search {
  flex: 1 1 260px;
  min-width: 0;
  max-width: 420px;
}

.menu-filter {
  flex: none;
  width: 130px;
}

.menu-result-bar {
  margin-bottom: 10px;
  font-size: 12.5px;
  color: var(--muted);
}

.menu-result-bar strong {
  color: var(--text);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.menu-guide {
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px dashed var(--line);
}

.menu-guide-title {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 10px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text);
}

.menu-guide-title .n-icon {
  color: var(--accent);
}

.menu-guide-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.menu-guide-item {
  display: flex;
  gap: 10px;
  min-width: 0;
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--surface-2);
}

.menu-guide-icon {
  flex: none;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border-radius: 8px;
  color: var(--accent);
  background: var(--accent-soft);
}

.menu-guide-icon-violet {
  color: var(--violet);
  background: var(--violet-soft);
}

.menu-guide-icon-warn {
  color: var(--warn);
  background: var(--warn-soft);
}

.menu-guide-heading {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text);
}

.menu-guide-item p {
  margin: 4px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--muted);
}

.menu-error {
  margin-bottom: 14px;
}

.menu-error-title {
  font-weight: 600;
}

.menu-error-desc {
  margin-top: 4px;
  font-size: 12.5px;
  line-height: 1.6;
}

.menu-error-retry {
  margin-top: 10px;
}

.menu-body :deep(.n-data-table-expand-trigger) {
  display: inline-flex;
  vertical-align: middle;
}

.menu-body :deep(.menu-name-cell) {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  max-width: calc(100% - 28px);
  vertical-align: middle;
}

.menu-body :deep(.menu-name-icon) {
  flex: none;
  color: var(--accent);
}

.menu-body :deep(.menu-name-text) {
  margin-right: 2px;
  font-weight: 600;
  color: var(--text);
}

.menu-body :deep(.menu-code) {
  display: inline-block;
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--surface-4);
  color: var(--text-2);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  white-space: nowrap;
}

.menu-body :deep(.menu-muted) {
  color: var(--muted);
  font-size: 12px;
}

.menu-body :deep(.menu-external-cell),
.menu-body :deep(.menu-access-cell) {
  display: flex;
  align-items: flex-start;
  flex-direction: column;
  gap: 4px;
  max-width: 100%;
}

.menu-body :deep(.menu-url-code) {
  display: block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
}

.menu-body :deep(.menu-sort) {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  color: var(--text-3);
}

.menu-body :deep(.menu-actions) {
  display: flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
}

.menu-form-error {
  margin-bottom: 14px;
}

.menu-form :deep(.n-form-item) {
  margin-bottom: 16px;
}

.menu-form :deep(.n-form-item-blank) {
  display: flex;
  flex-direction: column;
  align-items: stretch;
}

.form-hint {
  width: 100%;
  margin-top: 5px;
  font-size: 12px;
  line-height: 1.55;
  color: var(--muted);
}

.form-switch-row {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 34px;
}

.form-switch-hint {
  flex: 1;
  font-size: 12px;
  line-height: 1.5;
  color: var(--muted);
}

.form-sort {
  width: 170px;
}

@media (max-width: 1100px) {
  .menu-overview {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .menu-guide-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 760px) {
  .menu-body {
    padding: 12px;
  }

  .menu-shell {
    gap: 12px;
  }

  .menu-overview {
    gap: 10px;
  }

  .overview-card {
    gap: 10px;
    padding: 12px 12px 12px 14px;
  }

  .overview-icon {
    width: 32px;
    height: 32px;
  }

  .overview-value {
    font-size: 20px;
  }

  .menu-card-title {
    align-items: flex-start;
    flex-direction: column;
  }

  .menu-card :deep(.n-card__header) {
    flex-wrap: wrap;
    gap: 10px;
    padding: 14px 12px 10px;
  }

  .menu-card :deep(.n-card__content) {
    padding: 0 12px 14px;
  }

  .menu-search {
    flex-basis: 100%;
    max-width: none;
  }

  .menu-filter {
    flex: 1 1 120px;
    width: auto;
  }
}
</style>
