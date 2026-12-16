<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { NButton, NCheckbox, NIcon, NInput } from 'naive-ui'
import { authApi } from '../../api/auth'
import ThemeSwitcher from '../../components/ThemeSwitcher.vue'
import { useAuthStore } from '../../stores/auth'
import { useFilterStore } from '../../stores/filters'
import { useMenuStore } from '../../stores/menu'

const router = useRouter()
const route = useRoute()
const filtersStore = useFilterStore()

const REMEMBER_KEY = 'wh_login_remember'

interface RememberedLogin {
  empNo: string
  password: string
}

function readRemembered(): RememberedLogin | null {
  const raw = localStorage.getItem(REMEMBER_KEY)
  if (!raw) return null
  try {
    const parsed = JSON.parse(raw) as Partial<RememberedLogin>
    if (typeof parsed.empNo === 'string' && typeof parsed.password === 'string') {
      return { empNo: parsed.empNo, password: parsed.password }
    }
    return null
  } catch {
    return null
  }
}

const remembered = readRemembered()
const empNo = ref(remembered?.empNo ?? '')
const password = ref(remembered?.password ?? '')
const remember = ref(!!remembered)
const pending = ref(false)
const error = ref('')
const envLabel = import.meta.env.VITE_ENV_LABEL

async function submit() {
  if (pending.value) return
  const account = empNo.value.trim()
  if (!account || !password.value) {
    error.value = '请输入账号和密码'
    return
  }
  pending.value = true
  error.value = ''
  try {
    const result = await authApi.login({ empNo: account, password: password.value })
    const authStore = useAuthStore()
    const menuStore = useMenuStore()
    authStore.applyLogin(result)
    menuStore.reset()
    filtersStore.reset()
    try {
      await authStore.loadUser(true)
    } catch {
      try {
        await authStore.loadUser(true)
      } catch (retryError) {
        authStore.logout()
        menuStore.reset()
        throw retryError
      }
    }
    if (remember.value) {
      localStorage.setItem(REMEMBER_KEY, JSON.stringify({ empNo: account, password: password.value }))
    } else {
      localStorage.removeItem(REMEMBER_KEY)
    }
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    await router.replace(redirect.startsWith('/') ? redirect : '/')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '登录失败，请稍后重试'
  } finally {
    pending.value = false
  }
}
</script>

<template>
    <div class="login-page">
      <div class="login-theme-toggle">
        <ThemeSwitcher />
      </div>
      <section class="brand-panel">
        <div class="brand-grid" aria-hidden="true"></div>
        <div class="brand-orb" aria-hidden="true"></div>
        <div class="brand-content">
          <div class="brand-head">
            <span class="brand-mark">BI</span>
            <span class="brand-text">
              <span class="brand-name">数据分析平台</span>
              <span class="brand-sub">BI WORKSPACE</span>
            </span>
          </div>
          <div class="brand-eyebrow">
            <span class="eyebrow-dot" aria-hidden="true"></span>
            多业务统一分析门户
          </div>
          <h1>多业务数据分析平台</h1>
          <p class="brand-desc">
            统一汇聚业务数据，按权限呈现各业务看板与分析视图，让每一次决策都有据可依。
          </p>
          <ul class="brand-points">
            <li>
              <span class="point-icon" aria-hidden="true">
                <n-icon :size="17">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                    <rect x="3" y="3" width="7.5" height="7.5" rx="1.5" />
                    <rect x="13.5" y="3" width="7.5" height="7.5" rx="1.5" />
                    <rect x="3" y="13.5" width="7.5" height="7.5" rx="1.5" />
                    <rect x="13.5" y="13.5" width="7.5" height="7.5" rx="1.5" />
                  </svg>
                </n-icon>
              </span>
              <div>
                <div class="point-title">多业务看板</div>
                <div class="point-desc">工时、人事等业务模块统一入口，按权限动态呈现</div>
              </div>
            </li>
            <li>
              <span class="point-icon" aria-hidden="true">
                <n-icon :size="17">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                    <rect x="5" y="10" width="14" height="10" rx="2" />
                    <path d="M8.5 10V7.5a3.5 3.5 0 0 1 7 0V10" />
                  </svg>
                </n-icon>
              </span>
              <div>
                <div class="point-title">数据权限隔离</div>
                <div class="point-desc">菜单、页面与数据范围按角色精细授权</div>
              </div>
            </li>
            <li>
              <span class="point-icon" aria-hidden="true">
                <n-icon :size="17">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M4 19V5" />
                    <path d="M4 19h16" />
                    <path d="M7 15l3.5-4 3 2.5L18 8" />
                  </svg>
                </n-icon>
              </span>
              <div>
                <div class="point-title">趋势与洞察</div>
                <div class="point-desc">指标趋势、异常提醒与明细下钻一站完成</div>
              </div>
            </li>
          </ul>
          <div class="brand-modules" aria-label="业务模块">
            <span class="module-chip is-active">工时分析</span>
            <span class="module-chip">人事分析</span>
            <span class="module-chip">更多业务持续接入</span>
          </div>
        </div>
      </section>

      <main class="form-panel">
        <div class="login-card">
          <h2>账号登录</h2>
          <p class="login-sub">欢迎回来，请登录您的账号</p>
          <div class="login-field">
            <label for="login-account">账号</label>
            <n-input
              v-model:value="empNo"
              size="large"
              placeholder="请输入账号"
              autofocus
              :input-props="{ autocomplete: 'username', id: 'login-account' }"
              @keyup.enter="submit"
            >
              <template #prefix>
                <n-icon :size="16" aria-hidden="true">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                    <circle cx="12" cy="8" r="4" />
                    <path d="M4 20c0-3.6 3.6-6 8-6s8 2.4 8 6" />
                  </svg>
                </n-icon>
              </template>
            </n-input>
          </div>
          <div class="login-field">
            <label for="login-password">密码</label>
            <n-input
              v-model:value="password"
              type="password"
              size="large"
              show-password-on="click"
              placeholder="请输入密码"
              :input-props="{ autocomplete: 'current-password', id: 'login-password' }"
              @keyup.enter="submit"
            >
              <template #prefix>
                <n-icon :size="16" aria-hidden="true">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                    <rect x="4" y="10" width="16" height="10" rx="2" />
                    <path d="M8 10V7a4 4 0 0 1 8 0v3" />
                  </svg>
                </n-icon>
              </template>
            </n-input>
          </div>
          <div class="login-remember">
            <n-checkbox v-model:checked="remember">记住我</n-checkbox>
          </div>
          <p v-if="error" class="login-error">{{ error }}</p>
          <n-button class="login-submit" type="primary" size="large" block :loading="pending" @click="submit">
            登录
          </n-button>
          <p v-if="envLabel" class="login-env">{{ envLabel }}</p>
          <p class="login-tip">仅限授权人员访问 · 请妥善保管账号密码</p>
        </div>
      </main>
    </div>
</template>

<style scoped>
.login-page {
  position: relative;
  display: flex;
  min-height: 100vh;
  background: var(--bg);
}

.login-theme-toggle {
  position: absolute;
  top: 20px;
  right: 24px;
  z-index: 5;
}

.brand-panel {
  position: relative;
  flex: 0 0 57%;
  display: flex;
  align-items: center;
  overflow: hidden;
  padding: 64px clamp(48px, 6vw, 76px);
  background: var(--login-brand-bg);
  border-right: 1px solid var(--login-brand-border);
}

.brand-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(var(--login-grid-line) 1px, transparent 1px),
    linear-gradient(90deg, var(--login-grid-line) 1px, transparent 1px);
  background-size: 44px 44px;
  opacity: 0.55;
  mask-image: radial-gradient(circle at 32% 42%, #000 0%, transparent 72%);
  pointer-events: none;
}

.brand-orb {
  position: absolute;
  right: -180px;
  top: -140px;
  width: 460px;
  height: 460px;
  border-radius: 50%;
  background: radial-gradient(circle, var(--login-orb), transparent 66%);
  pointer-events: none;
}

.brand-content {
  position: relative;
  z-index: 1;
  max-width: 600px;
}

.brand-head {
  display: flex;
  align-items: center;
  gap: 13px;
  margin-bottom: 46px;
}

.brand-mark {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  border-radius: 11px;
  color: var(--on-accent);
  font-size: 15px;
  font-weight: 700;
  letter-spacing: 0.5px;
  background: var(--brand-gradient);
  box-shadow: var(--brand-shadow-lg);
}

.brand-text {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.brand-name {
  font-size: 16px;
  font-weight: 700;
  line-height: 1.2;
  color: var(--text);
}

.brand-sub {
  font-size: 9.5px;
  font-weight: 600;
  line-height: 1.2;
  letter-spacing: 2px;
  color: var(--muted);
}

.brand-eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 5px 11px;
  margin-bottom: 22px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  color: var(--accent);
  background: var(--eyebrow-bg);
}

.eyebrow-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--accent);
}

.brand-content h1 {
  margin: 0 0 16px;
  font-size: clamp(32px, 3.2vw, 44px);
  line-height: 1.24;
  letter-spacing: 0.5px;
  font-weight: 700;
  color: var(--brand-h1);
}

.brand-desc {
  margin: 0 0 40px;
  max-width: 520px;
  font-size: 16px;
  line-height: 1.85;
  color: var(--brand-desc);
}

.brand-points {
  display: grid;
  gap: 18px;
  margin: 0 0 42px;
  padding: 0;
  list-style: none;
}

.brand-points li {
  display: flex;
  align-items: flex-start;
  gap: 13px;
}

.point-icon {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 9px;
  color: var(--accent);
  background: var(--point-icon-bg);
  border: 1px solid var(--point-icon-border);
}

.point-title {
  margin-bottom: 3px;
  font-size: 14px;
  font-weight: 650;
  color: var(--text);
}

.point-desc {
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--point-desc);
}

.brand-modules {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.module-chip {
  padding: 7px 14px;
  border-radius: 8px;
  font-size: 12.5px;
  color: var(--chip-text);
  background: var(--chip-bg);
  border: 1px solid var(--chip-border);
}

.module-chip.is-active {
  color: var(--accent);
  border-color: var(--accent-border);
  background: var(--chip-active-bg);
  font-weight: 600;
}

.form-panel {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 18px;
  padding: 48px clamp(24px, 4vw, 48px);
  background: var(--login-form-bg);
}

.login-card {
  width: 100%;
  max-width: 420px;
  padding: 40px 38px 34px;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--card);
  box-shadow: var(--shadow-card-modal);
}

.login-card h2 {
  margin: 0 0 8px;
  font-size: 23px;
  letter-spacing: 0.3px;
  color: var(--text);
}

.login-sub {
  margin: 0 0 30px;
  font-size: 13.5px;
  color: var(--muted);
}

.login-field {
  margin-bottom: 19px;
}

.login-field label {
  display: block;
  margin-bottom: 8px;
  font-size: 13px;
  color: var(--text-2);
}

.login-field :deep(.n-input) {
  --n-height: 46px !important;
  --n-border: 1px solid var(--login-input-border) !important;
  --n-border-hover: 1px solid var(--accent) !important;
  --n-border-focus: 1px solid var(--accent) !important;
  --n-box-shadow-focus: 0 0 0 2px var(--login-submit-ring) !important;
  --n-border-radius: 8px !important;
}

.login-remember {
  margin: 4px 0 24px;
  font-size: 13px;
}

.login-error {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--bad);
}

.login-submit {
  height: 46px;
  font-size: 15px;
  font-weight: 600;
}

.login-env {
  margin: 24px 0 0;
  font-size: 12px;
  color: var(--login-tip);
  text-align: center;
}

.login-tip {
  margin: 14px 0 0;
  font-size: 12px;
  color: var(--login-tip);
  text-align: center;
}

@media (max-width: 900px) {
  .login-page {
    display: block;
    background:
      radial-gradient(800px 420px at 15% -10%, var(--login-mobile-glow), transparent 62%),
      linear-gradient(180deg, var(--login-mobile-top) 0%, var(--bg) 42%);
  }

  .brand-panel {
    display: none;
  }

  .form-panel {
    min-height: 100vh;
    padding: 64px 18px 32px;
    background: transparent;
  }

  .login-card {
    box-shadow: var(--shadow-card-modal-mobile);
  }
}
</style>
