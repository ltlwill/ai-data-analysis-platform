<script setup lang="ts">
import { computed, h, onMounted, ref } from 'vue'
import {
  NButton,
  NCard,
  NDataTable,
  NEmpty,
  NIcon,
  NInput,
  NPagination,
  NSelect,
  NSpin,
  NTag,
  NTree,
  useMessage,
  type DataTableColumns,
  type TreeOption,
} from 'naive-ui'
import { OptionsOutline, SaveOutline, SearchOutline } from '@vicons/ionicons5'
import PageHeader from '../../layouts/PageHeader.vue'
import {
  accessApi,
  type AuthorizedUser,
  type BusinessNode,
  type EmployeeOption,
} from '../../api/access'
import { useAuthStore } from '../../stores/auth'
import { useMenuStore } from '../../stores/menu'

const message = useMessage()
const auth = useAuthStore()
const menuStore = useMenuStore()

const users = ref<AuthorizedUser[]>([])
const total = ref(0)
const listKeyword = ref('')
const listLoading = ref(false)
const page = ref(1)
const pageSize = 20

const catalog = ref<BusinessNode[]>([])
const catalogLoading = ref(false)
const catalogError = ref(false)

const empNo = ref('')
const empName = ref<string | null>(null)
const employeeOptions = ref<EmployeeOption[]>([])
const employeeLoading = ref(false)
const checkedKeys = ref<string[]>([])
const saving = ref(false)
const editorLoading = ref(false)
const permissionError = ref(false)

/** 请求序号：只有最新一次请求的结果允许写入界面，避免快速切换人员时旧响应覆盖 */
let permissionSeq = 0
let employeeSeq = 0

function employeeLabel(targetEmpNo: string, targetEmpName: string) {
  return [targetEmpNo, targetEmpName].filter(part => part.length > 0).join(' ')
}

const employeeSelectOptions = computed(() =>
  employeeOptions.value.map(item => ({
    label: employeeLabel(item.empNo, item.empName),
    value: item.empNo,
  })),
)

const allPermissionCodes = computed(
  () => new Set(catalog.value.flatMap(biz => biz.permissions.map(item => item.code))),
)

const selectedPermissionCodes = computed(() =>
  checkedKeys.value.filter(key => allPermissionCodes.value.has(key)),
)

const treeData = computed<TreeOption[]>(() =>
  catalog.value.map(biz => ({
    key: `biz:${biz.code}`,
    label: biz.name,
    disabled: biz.status !== 0,
    children: biz.permissions.map(permission => ({
      key: permission.code,
      label: permission.name,
      disabled: permission.status !== 0
        || (permission.code === 'system:admin' && !auth.hasPermission('system:admin')),
    })),
  })),
)

const columns: DataTableColumns<AuthorizedUser> = [
  { title: '工号', key: 'empNo', width: 110, fixed: 'left' },
  { title: '姓名', key: 'empName', width: 110, render: row => row.empName || '-' },
  {
    title: '权限数',
    key: 'permissions',
    width: 90,
    render: row => h(NTag, { size: 'small', type: 'info' }, { default: () => row.permissions.length }),
  },
  {
    title: '操作',
    key: 'actions',
    width: 88,
    fixed: 'right',
    render: row =>
      h(NButton, { size: 'tiny', secondary: true, onClick: () => editUser(row) }, {
        icon: () => h(NIcon, { size: 14 }, { default: () => h(OptionsOutline) }),
        default: () => '调整',
      }),
  },
]

async function loadCatalog() {
  catalogLoading.value = true
  catalogError.value = false
  try {
    catalog.value = await accessApi.catalog()
  } catch (error) {
    catalogError.value = true
    message.error(error instanceof Error ? error.message : '权限目录加载失败')
  } finally {
    catalogLoading.value = false
  }
}

async function loadUsers() {
  listLoading.value = true
  try {
    const result = await accessApi.users({
      keyword: listKeyword.value.trim(),
      page: page.value,
      size: pageSize,
    })
    users.value = result.items
    total.value = result.total
  } catch (error) {
    message.error(error instanceof Error ? error.message : '已授权人员加载失败')
  } finally {
    listLoading.value = false
  }
}

/** 检索条件变化后必须回到第一页，避免出现空页 */
function searchUsers() {
  page.value = 1
  void loadUsers()
}

function onClearKeyword() {
  listKeyword.value = ''
  searchUsers()
}

async function onEmployeeSearch(keyword: string) {
  employeeSeq += 1
  const seq = employeeSeq
  if (!keyword.trim()) {
    employeeOptions.value = []
    employeeLoading.value = false
    ensureEmployeeOption(empNo.value, empName.value)
    return
  }
  employeeLoading.value = true
  try {
    const found = await accessApi.employees(keyword.trim())
    if (seq !== employeeSeq) return
    employeeOptions.value = found
    ensureEmployeeOption(empNo.value, empName.value)
  } catch (error) {
    if (seq !== employeeSeq) return
    message.error(error instanceof Error ? error.message : '人员搜索失败')
  } finally {
    if (seq === employeeSeq) employeeLoading.value = false
  }
}

/** 下拉只保留远程检索结果，已选人员可能不在其中，需补回以免选择框显示空白 */
function ensureEmployeeOption(targetEmpNo: string, targetEmpName: string | null) {
  if (!targetEmpNo) return
  if (employeeOptions.value.some(item => item.empNo === targetEmpNo)) return
  employeeOptions.value = [{ empNo: targetEmpNo, empName: targetEmpName ?? '' }, ...employeeOptions.value]
}

async function loadPermissions(targetEmpNo: string) {
  permissionSeq += 1
  const seq = permissionSeq
  if (!targetEmpNo) {
    checkedKeys.value = []
    permissionError.value = false
    editorLoading.value = false
    return
  }
  editorLoading.value = true
  permissionError.value = false
  try {
    const codes = await accessApi.permissions(targetEmpNo)
    // 过期请求（已切到别人或已有更新的请求）不允许写回界面
    if (seq !== permissionSeq || targetEmpNo !== empNo.value) return
    checkedKeys.value = codes
  } catch (error) {
    if (seq !== permissionSeq || targetEmpNo !== empNo.value) return
    // 加载失败时该人员视为没有可确认的授权，绝不保留上一个人的勾选
    checkedKeys.value = []
    permissionError.value = true
    message.error(error instanceof Error ? error.message : '权限加载失败')
  } finally {
    if (seq === permissionSeq) editorLoading.value = false
  }
}

function onEmployeeSelect(value: string | null) {
  const nextEmpNo = value ?? ''
  const changed = nextEmpNo !== empNo.value
  empNo.value = nextEmpNo
  const option = employeeOptions.value.find(item => item.empNo === nextEmpNo)
  empName.value = option?.empName ?? null
  if (changed) {
    // 切换人员的瞬间清空勾选，避免在新权限返回前把上一个人的权限保存到新人员
    checkedKeys.value = []
    permissionError.value = false
  }
  void loadPermissions(nextEmpNo)
}

function editUser(row: AuthorizedUser) {
  empNo.value = row.empNo
  empName.value = row.empName
  ensureEmployeeOption(row.empNo, row.empName)
  checkedKeys.value = [...row.permissions]
  permissionError.value = false
  void loadPermissions(row.empNo)
}

function onCheckedChange(keys: Array<string | number>) {
  checkedKeys.value = keys.map(String)
}

async function save() {
  if (!empNo.value) {
    message.warning('请先选择人员')
    return
  }
  if (catalogError.value || !catalog.value.length) {
    message.warning('权限目录尚未加载，暂不能保存')
    return
  }
  // 保存期间切换到别人也不影响本次提交目标：始终写向点击时表头显示的人员
  const targetEmpNo = empNo.value
  const targetEmpName = empName.value
  saving.value = true
  try {
    await accessApi.savePermissions(targetEmpNo, {
      empName: targetEmpName || null,
      permissions: selectedPermissionCodes.value,
    })
    message.success('授权已保存，对该用户立即生效')
    if (empNo.value === targetEmpNo) {
      // 后端会丢弃已停用/未知权限码，重新拉取权威结果避免它们仍显示为勾选
      await loadPermissions(targetEmpNo)
    }
    await loadUsers()
    if (!users.value.length && page.value > 1) {
      // 删掉末页最后一条后，回退一页避免停留在空页
      page.value -= 1
      await loadUsers()
    }
    if (targetEmpNo === auth.user?.empNo) {
      await auth.loadUser(true)
      await menuStore.load(true)
    }
  } catch (error) {
    message.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    saving.value = false
  }
}

function onPageChange(next: number) {
  page.value = next
  void loadUsers()
}

onMounted(() => {
  void Promise.all([loadCatalog(), loadUsers()])
})
</script>

<template>
  <div class="access-page">
    <PageHeader title="权限分配" subtitle="按人员分配菜单与操作权限，目录与菜单管理保持一致" />
    <main class="access-body">
      <n-card title="已授权人员" class="access-list">
        <div class="access-toolbar">
          <n-input
            v-model:value="listKeyword"
            clearable
            placeholder="工号 / 姓名"
            @keyup.enter="searchUsers"
            @clear="onClearKeyword"
          />
          <n-button type="primary" secondary :loading="listLoading" @click="searchUsers">
            <template #icon>
              <n-icon><SearchOutline /></n-icon>
            </template>
            查询
          </n-button>
        </div>
        <n-data-table
          :columns="columns"
          :data="users"
          :loading="listLoading"
          :bordered="false"
          size="small"
          :scroll-x="420"
        >
          <template #empty>还没有已授权人员</template>
        </n-data-table>
        <n-pagination
          v-if="total > pageSize"
          class="access-pagination"
          :page="page"
          :page-size="pageSize"
          :item-count="total"
          @update:page="onPageChange"
        />
      </n-card>

      <n-card title="授权编辑" class="access-editor">
        <div class="access-toolbar">
          <n-select
            :value="empNo || null"
            filterable
            remote
            clearable
            placeholder="搜索并选择人员"
            :options="employeeSelectOptions"
            :loading="employeeLoading"
            @search="onEmployeeSearch"
            @update:value="onEmployeeSelect"
          />
          <n-button
            type="primary"
            :loading="saving"
            :disabled="!empNo || editorLoading || permissionError || catalogError || !catalog.length"
            @click="save"
          >
            <template #icon>
              <n-icon><SaveOutline /></n-icon>
            </template>
            保存授权
          </n-button>
        </div>
        <div v-if="empNo" class="access-target">
          当前人员：<strong>{{ empName || '-' }}</strong>（{{ empNo }}），已选 {{ selectedPermissionCodes.length }} 项
          <span v-if="permissionError" class="access-target-error">（权限加载失败，请重新选择人员后再保存）</span>
        </div>
        <n-spin :show="catalogLoading || editorLoading">
          <n-tree
            v-if="treeData.length"
            block-line
            cascade
            checkable
            default-expand-all
            :selectable="false"
            :data="treeData"
            :checked-keys="checkedKeys"
            @update:checked-keys="onCheckedChange"
          />
          <n-empty v-else-if="catalogError" description="权限目录加载失败，请稍后重试" />
          <n-empty v-else-if="!catalogLoading" description="权限目录为空，请先执行权限库初始化脚本" />
        </n-spin>
      </n-card>
    </main>
  </div>
</template>

<style scoped>
.access-page {
  min-height: calc(100vh - var(--topbar-height));
}

.access-body {
  display: grid;
  grid-template-columns: minmax(360px, 0.9fr) minmax(420px, 1.1fr);
  gap: 16px;
  padding: 28px;
}

.access-toolbar {
  display: flex;
  gap: 10px;
  margin-bottom: 14px;
}

.access-toolbar > :first-child {
  flex: 1;
}

.access-pagination {
  margin-top: 14px;
  justify-content: flex-end;
}

.access-target {
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--muted);
}

.access-target-error {
  color: var(--bad);
}

@media (max-width: 1100px) {
  .access-body {
    grid-template-columns: 1fr;
  }
}
</style>
