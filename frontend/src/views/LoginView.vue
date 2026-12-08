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
  <main class="login-page">
    <section class="login-intro">
      <div class="brand"><span class="brand-mark" aria-hidden="true"><i /><i /><i /></span><strong>智慧农业</strong></div>
      <div>
        <h1>智慧农业<br />综合管理平台</h1>
        <p>管理地块与农事计划，实时了解环境和设备状态，记录从田间生产到产品溯源的全过程。</p>
      </div>
      <router-link to="/trace">产品溯源查询 ↗</router-link>
    </section>
    <section class="login-body">
      <form class="login-card field-stack" @submit.prevent="login">
        <header><h2>账号登录</h2><p>使用已分配的平台账号和验证码登录。</p></header>
        <label class="field"><span>用户名</span><input v-model="form.username" autocomplete="username" required maxlength="32" /></label>
        <label class="field"><span>密码</span>
          <input v-model="form.password" type="password" autocomplete="current-password" required maxlength="64" />
        </label>
        <div class="captcha-row">
          <label class="field"><span>验证码</span><input v-model="form.captchaCode" inputmode="numeric" required maxlength="4" autocomplete="off" /></label>
          <button type="button" class="captcha" :disabled="captchaBusy || busy" aria-label="刷新验证码" title="刷新验证码" @click="refreshCaptcha">
            <img v-if="image" :src="image" alt="登录验证码" /><span v-else>{{ captchaBusy ? '加载中' : '点击获取' }}</span>
          </button>
        </div>
        <label class="check"><input v-model="remember" type="checkbox" /> 记住用户名</label>
        <p v-if="error || captchaError" class="status-message error" role="alert">{{ error || captchaError }}</p>
        <el-button type="primary" native-type="submit" size="large" :loading="busy" :disabled="!form.captchaId">登录</el-button>
      </form>
    </section>
  </main>
</template>
