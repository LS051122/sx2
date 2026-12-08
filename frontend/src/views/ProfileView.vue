<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { authApi } from '../api/auth'
import { useSession } from '../stores/session'
import { display } from '../utils/display'

const session = useSession()
const router = useRouter()
const oldPassword = ref('')
const newPassword = ref('')
const repeat = ref('')
const busy = ref(false)
const error = ref('')

async function updatePassword() {
  if (busy.value) return
  error.value = ''
  if (newPassword.value !== repeat.value) {
    error.value = '两次输入的新密码不一致'
    return
  }
  busy.value = true
  try {
    await authApi.password(oldPassword.value, newPassword.value)
    session.clear()
    await router.replace('/login')
    ElMessage.success('密码已更新，请重新登录')
  } catch (problem) {
    error.value = (problem as Error).message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <header class="page-heading"><div><h1>个人中心</h1><p>查看账号信息并修改登录密码。</p></div></header>
  <div class="split">
    <section class="panel section-card">
      <h2>账号信息</h2>
      <dl class="details">
        <div><dt>用户名</dt><dd>{{ session.user?.username }}</dd></div>
        <div><dt>姓名</dt><dd>{{ session.user?.realName }}</dd></div>
        <div><dt>角色</dt><dd>{{ display(session.user?.role) }}</dd></div>
        <div><dt>授权地块</dt><dd>{{ session.user?.role === 'ADMIN' ? '全部地块' : display(session.user?.plotIds) }}</dd></div>
      </dl>
    </section>
    <section class="panel section-card">
      <h2>修改密码</h2>
      <form class="field-stack" @submit.prevent="updatePassword">
        <label class="field"><span>当前密码</span><input v-model="oldPassword" type="password" required autocomplete="current-password" maxlength="64" /></label>
        <label class="field"><span>新密码（8–64 字符）</span><input v-model="newPassword" type="password" required autocomplete="new-password" minlength="8" maxlength="64" /></label>
        <label class="field"><span>确认新密码</span><input v-model="repeat" type="password" required autocomplete="new-password" minlength="8" maxlength="64" /></label>
        <p v-if="error" class="status-message error" role="alert">{{ error }}</p>
        <el-button type="primary" native-type="submit" :loading="busy">保存密码</el-button>
      </form>
    </section>
  </div>
</template>
