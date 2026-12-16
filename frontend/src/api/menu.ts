import { request } from './http'

export type MenuNodeType = 'group' | 'leaf'
export type MenuLinkType = 'internal' | 'external'
export type MenuOpenMode = 'iframe' | 'new_tab'
export type MenuAccessMode = 'public' | 'permission'

export interface MenuNode {
  id: number
  parentId: number | null
  nodeType: MenuNodeType
  title: string
  routeName: string | null
  linkType: MenuLinkType
  externalUrl: string | null
  openMode: MenuOpenMode
  icon: string | null
  permissionCode: string | null
  accessMode: MenuAccessMode
  description: string | null
  sort: number
  showInPortal: boolean
  cacheEnabled: boolean
  status: number
  core: boolean
  children: MenuNode[]
}

export interface MenuSavePayload {
  parentId: number | null
  nodeType: MenuNodeType
  title: string
  routeName: string | null
  linkType: MenuLinkType
  externalUrl: string | null
  openMode: MenuOpenMode
  icon: string | null
  permissionCode: string | null
  accessMode: MenuAccessMode
  description: string | null
  sort: number
  showInPortal: boolean
  cacheEnabled: boolean
  status: number
}

export interface MenuPermissionOption {
  code: string
  name: string
  bizCode: string
  bizName: string
  category: string
  status: number
}

export const menuApi = {
  current: () => request<MenuNode[]>({ url: '/menu/current' }),
  tree: () => request<MenuNode[]>({ url: '/system/menu/tree' }),
  permissionOptions: () =>
    request<MenuPermissionOption[]>({ url: '/system/menu/permission-options' }),
  create: (payload: MenuSavePayload) =>
    request<MenuNode>({ url: '/system/menu/items', method: 'post', data: payload }),
  update: (id: number, payload: MenuSavePayload) =>
    request<MenuNode>({ url: `/system/menu/items/${id}`, method: 'put', data: payload }),
  remove: (id: number) =>
    request<void>({ url: `/system/menu/items/${id}`, method: 'delete' }),
}
