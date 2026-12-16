import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { authApi, type LoginUser } from '../api/auth'
import { clearAuth, getToken, setAuth } from '../api/token'

export const useAuthStore = defineStore('auth', () => {
  const user = ref<LoginUser | null>(null)
  const loaded = ref(false)

  const permissions = computed(() => user.value?.permissions ?? [])

  function hasPermission(code: string): boolean {
    const list = permissions.value
    return list.includes('*') || list.includes(code)
  }

  async function loadUser(force = false): Promise<LoginUser | null> {
    if (!getToken()) {
      user.value = null
      loaded.value = true
      return null
    }
    if (loaded.value && !force) {
      return user.value
    }
    const me = await authApi.me()
    user.value = me
    loaded.value = true
    return me
  }

  function applyLogin(
    result: { token: string; empNo: string; name: string },
    permissions: string[] = [],
  ) {
    setAuth(result.token, { empNo: result.empNo, name: result.name })
    user.value = { empNo: result.empNo, name: result.name, workStatus: '', permissions }
    loaded.value = false
  }

  function logout() {
    clearAuth()
    user.value = null
    loaded.value = false
  }

  return { user, loaded, permissions, hasPermission, loadUser, applyLogin, logout }
})
