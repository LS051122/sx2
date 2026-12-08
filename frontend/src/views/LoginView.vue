<script setup lang="ts">
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authApi } from '../api/auth'
import { safeReturn } from '../router'
import { useSession } from '../stores/session'

const remembered = 'smart-agri-account'
const route = useRoute()
const router = useRouter()
const session = useSession()
const oldAccount = localStorage.getItem(remembered)
const remember = ref(!!oldAccount)
const form = reactive({ username: oldAccount ?? '', password: '', captchaId: '', captchaCode: '' })
const image = ref('')
const captchaBusy = ref(false)
const busy = ref(false)
const error = ref(route.query.expired ? '会话已失效，请重新登录。' : '')
const captchaError = ref('')
let expiry: ReturnType<typeof setTimeout> | undefined
let active = true

async function refreshCaptcha() {
  if (captchaBusy.value) return
  captchaBusy.value = true
  captchaError.value = ''
  form.captchaCode = ''
  form.captchaId = ''
  image.value = ''
  clearTimeout(expiry)
  try {
    const captcha = await authApi.captcha()
    if (!active) return
    form.captchaId = captcha.captchaId
    image.value = `data:image/png;base64,${captcha.imageBase64}`
    expiry = setTimeout(() => {
      form.captchaId = ''
      captchaError.value = '验证码已过期，请点击刷新。'
    }, captcha.expiresIn * 1000)
  } catch (problem) {
    captchaError.value = (problem as Error).message
  } finally {
    captchaBusy.value = false
  }
}

async function login() {
  if (!form.captchaId || busy.value) return
  busy.value = true
  error.value = ''
  try {
    await session.login({ ...form, username: form.username.trim(), captchaCode: form.captchaCode.trim() })
    if (remember.value) localStorage.setItem(remembered, form.username.trim())
    else localStorage.removeItem(remembered)
    await router.replace(safeReturn(route.query.next))
  } catch (problem) {
    error.value = (problem as Error).message
    await refreshCaptcha()
  } finally {
    busy.value = false
  }
}

onMounted(refreshCaptcha)
onUnmounted(() => { active = false; clearTimeout(expiry) })
</script>

<template>
  <div class="auth-shell">
    <header class="auth-topbar">
      <div class="auth-brand">
        <span class="auth-brand-mark" aria-hidden="true">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none">
            <path d="M12 3L19.8 7.5V16.5L12 21L4.2 16.5V7.5L12 3Z" stroke="currentColor" stroke-width="1.6" />
            <path d="M12 7.5V16.5M8 10L12 12.2L16 10" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </span>
        <span class="auth-brand-name">智慧农业</span>
      </div>
      <router-link class="auth-pill-link" to="/trace">
        <span>产品溯源查询</span>
        <span aria-hidden="true">↗</span>
      </router-link>
    </header>

    <main class="auth-main">
      <section class="auth-center">
        <div class="auth-hero">
          <span class="auth-eyebrow">SMART AGRI · PLATFORM</span>
          <h1>智慧农业综合管理平台</h1>
          <p class="auth-lead">使用已分配的平台账号和验证码登录工作台。</p>
        </div>

        <form class="signin-card" @submit.prevent="login">
          <header class="signin-head">
            <h2>账号登录</h2>
          </header>

          <div class="signin-fields">
            <label class="signin-field">
              <span>用户名</span>
              <input
                v-model="form.username"
                autocomplete="username"
                placeholder="请输入用户名"
                required
                maxlength="32"
              />
            </label>

            <label class="signin-field">
              <span>密码</span>
              <input
                v-model="form.password"
                type="password"
                autocomplete="current-password"
                placeholder="请输入密码"
                required
                maxlength="64"
              />
            </label>

            <div class="signin-captcha-row">
              <label class="signin-field">
                <span>验证码</span>
                <input
                  v-model="form.captchaCode"
                  class="mono-input"
                  inputmode="numeric"
                  placeholder="4位数字"
                  required
                  maxlength="4"
                  autocomplete="off"
                />
              </label>
              <button
                type="button"
                class="signin-captcha-box"
                :disabled="captchaBusy || busy"
                aria-label="刷新验证码"
                title="点击刷新验证码"
                @click="refreshCaptcha"
              >
                <img v-if="image" :src="image" alt="登录验证码" />
                <span v-else>{{ captchaBusy ? '加载中…' : '点击获取' }}</span>
              </button>
            </div>
          </div>

          <div class="signin-options">
            <label class="signin-check">
              <input v-model="remember" type="checkbox" />
              <span>记住用户名</span>
            </label>
            <button
              type="button"
              class="signin-refresh-link"
              :disabled="captchaBusy || busy"
              @click="refreshCaptcha"
            >
              换一张验证码
            </button>
          </div>

          <p v-if="error || captchaError" class="status-message error" role="alert">
            {{ error || captchaError }}
          </p>

          <el-button
            class="signin-submit"
            type="primary"
            native-type="submit"
            size="large"
            :loading="busy"
            :disabled="!form.captchaId"
          >
            登录工作台
          </el-button>
        </form>
      </section>
    </main>
  </div>
</template>

<style scoped>
.auth-shell {
  min-height: 100vh;
  background: var(--ds-canvas);
  color: var(--ds-ink-primary);
  display: flex;
  flex-direction: column;
}

.auth-topbar {
  height: 64px;
  padding: 0 32px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--ds-hairline-soft);
  background: rgba(251, 251, 251, 0.85);
  backdrop-filter: blur(8px);
  position: sticky;
  top: 0;
  z-index: 10;
}

.auth-brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.auth-brand-mark {
  width: 30px;
  height: 30px;
  border-radius: 8px;
  display: grid;
  place-items: center;
  color: var(--ds-accent-teal);
  background: var(--ds-accent-teal-soft);
}

.auth-brand-name {
  font-family: var(--ds-font-serif);
  font-size: 18px;
  font-weight: 500;
  letter-spacing: -0.01em;
  color: var(--ds-ink-primary);
}

.auth-pill-link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 14px;
  border-radius: 999px;
  border: 1px solid var(--ds-hairline);
  background: var(--ds-surface);
  color: var(--ds-ink-primary);
  font-size: 13px;
  font-weight: 500;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.auth-pill-link:hover {
  background: var(--ds-surface-muted);
  border-color: var(--ds-ink-tertiary);
}

.auth-main {
  flex: 1;
  width: 100%;
  display: grid;
  place-items: center;
  padding: 40px 20px 64px;
}

.auth-center {
  width: 100%;
  max-width: 420px;
  display: grid;
  gap: 24px;
}

.auth-hero {
  display: grid;
  justify-items: center;
  text-align: center;
  gap: 10px;
}

.auth-eyebrow {
  display: inline-flex;
  align-items: center;
  padding: 3px 10px;
  border-radius: 999px;
  background: var(--ds-accent-teal-soft);
  color: var(--ds-accent-teal);
  font-family: var(--ds-font-mono);
  font-size: 11px;
  font-weight: 500;
  letter-spacing: 0.06em;
}

.auth-hero h1 {
  margin: 0;
  font-family: var(--ds-font-serif);
  font-size: clamp(26px, 3vw, 32px);
  font-weight: 400;
  line-height: 1.2;
  letter-spacing: -0.02em;
  color: var(--ds-ink-primary);
}

.auth-lead {
  margin: 0;
  font-size: 14px;
  line-height: 1.6;
  color: var(--ds-ink-secondary);
}

.signin-card {
  background: var(--ds-surface);
  border: 1px solid var(--ds-hairline);
  border-radius: 16px;
  padding: 28px;
  box-shadow: var(--ds-shadow-md);
  display: grid;
  gap: 18px;
}

.signin-head h2 {
  margin: 0;
  font-family: var(--ds-font-serif);
  font-size: 22px;
  font-weight: 400;
  letter-spacing: -0.015em;
  color: var(--ds-ink-primary);
}

.signin-fields {
  display: grid;
  gap: 14px;
}

.signin-field {
  display: grid;
  gap: 6px;
}

.signin-field > span {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--ds-ink-secondary);
}

.signin-field input {
  width: 100%;
  height: 38px;
  padding: 0 12px;
  border-radius: 10px;
  border: 1px solid var(--ds-hairline);
  background: var(--ds-surface);
  color: var(--ds-ink-primary);
  font-size: 14px;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.signin-field input::placeholder {
  color: var(--ds-ink-tertiary);
}

.signin-field input:focus {
  outline: none;
  border-color: var(--ds-accent-teal);
  box-shadow: 0 0 0 3px rgba(1, 106, 113, 0.1);
}

.mono-input {
  font-family: var(--ds-font-mono);
  letter-spacing: 0.14em;
}

.signin-captcha-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 128px;
  gap: 10px;
  align-items: end;
}

.signin-captcha-box {
  height: 38px;
  padding: 0;
  border-radius: 10px;
  border: 1px solid var(--ds-hairline);
  background: var(--ds-surface-muted);
  color: var(--ds-ink-secondary);
  font-size: 12px;
  cursor: pointer;
  overflow: hidden;
  display: grid;
  place-items: center;
  transition: border-color 0.15s ease;
}

.signin-captcha-box:hover:not(:disabled) {
  border-color: var(--ds-accent-teal);
}

.signin-captcha-box:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.signin-captcha-box img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.signin-options {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.signin-check {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--ds-ink-secondary);
  cursor: pointer;
  user-select: none;
}

.signin-check input {
  width: 15px;
  height: 15px;
  accent-color: var(--ds-primary);
  margin: 0;
}

.signin-refresh-link {
  border: 0;
  background: transparent;
  padding: 0;
  color: var(--ds-accent-teal);
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
}

.signin-refresh-link:hover:not(:disabled) {
  text-decoration: underline;
}

.signin-refresh-link:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.signin-submit {
  width: 100%;
  height: 40px;
  font-size: 14px;
  font-weight: 500;
}

@media (max-width: 640px) {
  .auth-topbar {
    padding: 0 16px;
  }

  .auth-main {
    padding: 28px 16px 48px;
  }

  .signin-card {
    padding: 22px;
  }
}
</style>
