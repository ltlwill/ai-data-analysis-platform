import { request } from './http'

export interface PermissionNode {
  code: string
  name: string
  category: string
  sort: number
  status: number
}

export interface BusinessNode {
  code: string
  name: string
  sort: number
  status: number
  permissions: PermissionNode[]
}

export interface AuthorizedUser {
  empNo: string
  empName: string | null
  permissions: string[]
}

export interface AuthorizedUserPage {
  items: AuthorizedUser[]
  total: number
}

export interface EmployeeOption {
  empNo: string
  empName: string
}

export interface SavePermissionsPayload {
  empName: string | null
  permissions: string[]
}

export const accessApi = {
  catalog: () => request<BusinessNode[]>({ url: '/system/access/catalog' }),
  employees: (keyword: string) =>
    request<EmployeeOption[]>({ url: '/system/access/employees', params: { keyword } }),
  users: (params: { keyword?: string; page?: number; size?: number }) =>
    request<AuthorizedUserPage>({ url: '/system/access/users', params }),
  permissions: (empNo: string) =>
    request<string[]>({ url: `/system/access/users/${encodeURIComponent(empNo)}/permissions` }),
  savePermissions: (empNo: string, payload: SavePermissionsPayload) =>
    request<string[]>({
      url: `/system/access/users/${encodeURIComponent(empNo)}/permissions`,
      method: 'put',
      data: payload,
    }),
}
