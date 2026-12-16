<script setup lang="ts">
import { computed, ref } from 'vue'
import { NButton, NResult, NSpace, useMessage } from 'naive-ui'
import { useRouter } from 'vue-router'
import { authApi } from '../../api/auth'
import { useAuthStore } from '../../stores/auth'
import { useMenuStore } from '../../stores/menu'

const router = useRouter()
const auth = useAuthStore()
const menuStore = useMenuStore()
const message = useMessage()
const refreshing = ref(false)

const accountLabel = computed(() => {
  const name = auth.user?.name?.trim()
  const empNo = auth.user?.empNo?.trim()
  if (name && empNo) return `${name}（${empNo}）`
  return name || empNo || '当前账号'
})

async function refreshPermissions() {
  if (refreshing.value) return
  refreshing.value = true
  try {
    await auth.loadUser(true)
    await menuStore.load(true)
    message.success('权限已刷新')
    await router.replace({ name: 'portal' })
  } catch (e) {
    message.error(e instanceof Error ? e.message : '权限刷新失败，请稍后重试')
  } finally {
    refreshing.value = false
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
  <div class="forbidden-page">
    <div class="forbidden-card">
      <n-result
        status="403"
        title="无访问权限"
        description="当前账号未开通该功能，请联系管理员开通对应业务权限。"
      >
        <template #footer>
          <div class="forbidden-footer">
            <p class="account-line">当前账号：{{ accountLabel }}</p>
            <p class="hint-line">如需使用该看板，请「联系管理员开通」，开通后可点击「刷新权限」直接进入。</p>
            <n-space justify="center">
              <n-button type="primary" :loading="refreshing" @click="refreshPermissions">
                刷新权限
              </n-button>
              <n-button quaternary @click="logout">退出登录</n-button>
            </n-space>
          </div>
        </template>
      </n-result>
    </div>
  </div>
</template>

<style scoped>
.forbidden-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  padding: 32px 20px;
  background: var(--bg);
}

.forbidden-card {
  width: 100%;
  max-width: 560px;
  padding: 28px 24px;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--card);
  box-shadow: var(--shadow);
}

.forbidden-footer {
  display: grid;
  gap: 10px;
}

.account-line {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
}

.hint-line {
  margin: 0 0 6px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--muted);
}
</style>
