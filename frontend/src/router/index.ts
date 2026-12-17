import { createRouter, createWebHistory } from 'vue-router'
import PortalLayout from '../layouts/PortalLayout.vue'
import PortalHomeView from '../views/portal/PortalHomeView.vue'
import DashboardView from '../business/workhours/views/DashboardView.vue'
import HrPlaceholderView from '../business/hr/views/HrPlaceholderView.vue'
import SalaryAnalysisView from '../business/hr/views/SalaryAnalysisView.vue'
import LoginView from '../views/auth/LoginView.vue'
import ExternalView from '../views/ExternalView.vue'
import ForbiddenView from '../views/error/ForbiddenView.vue'
import AccessManageView from '../views/system/AccessManageView.vue'
import MenuManageView from '../views/system/MenuManageView.vue'
import { getToken } from '../api/token'
import { useAuthStore } from '../stores/auth'
import { useMenuStore } from '../stores/menu'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: PortalLayout,
      children: [
        {
          path: '',
          name: 'portal',
          component: PortalHomeView,
        },
        {
          path: 'work-hours',
          name: 'work-hours',
          component: DashboardView,
        },
        {
          path: 'hr',
          name: 'hr',
          component: HrPlaceholderView,
        },
        {
          path: 'hr/salary',
          name: 'hr-salary',
          component: SalaryAnalysisView,
        },
        {
          path: 'system/access',
          name: 'system-access',
          component: AccessManageView,
        },
        {
          path: 'system/menu',
          name: 'system-menu',
          component: MenuManageView,
        },
        {
          path: 'external/:menuId',
          name: 'external-view',
          component: ExternalView,
        },
      ],
    },
    { path: '/login', name: 'login', component: LoginView },
    { path: '/403', name: 'forbidden', component: ForbiddenView },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach(async (to) => {
  const authed = Boolean(getToken())
  if (to.name === 'login') {
    return authed ? { name: 'portal' } : true
  }
  if (to.name === 'forbidden') {
    // 403 页始终可访问，避免重定向循环
    return true
  }
  if (!authed) {
    return { name: 'login', query: to.fullPath === '/' ? {} : { redirect: to.fullPath } }
  }
  const auth = useAuthStore()
  try {
    await auth.loadUser()
  } catch {
    // 权限接口异常时保持会话；页面级校验按无权限处理，避免登录循环
  }
  const menu = useMenuStore()
  await menu.load()
  let allowed = false
  if (to.name === 'external-view') {
    const raw = Array.isArray(to.params.menuId) ? to.params.menuId[0] : to.params.menuId
    const menuId = Number(raw)
    allowed = Number.isInteger(menuId) && menuId > 0 && menu.canAccessExternal(menuId)
  } else {
    allowed = menu.canAccessRoute(typeof to.name === 'string' ? to.name : null)
  }
  if (!allowed) {
    return { name: 'forbidden' }
  }
  return true
})

export default router
