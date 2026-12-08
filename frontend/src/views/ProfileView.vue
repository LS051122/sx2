<script setup lang="ts">
import { computed, ref } from 'vue'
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
const initial = computed(() => String(session.user?.realName || session.user?.username || '?').slice(0, 1))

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
  <div class="profile-view">
    <header class="page-heading">
      <div>
        <h1>个人中心</h1>
        <p>查看账号信息并修改登录密码。</p>
      </div>
    </header>

    <div class="profile-grid">
      <section class="panel section-card profile-card">
        <div class="profile-identity">
          <span class="profile-avatar" aria-hidden="true">{{ initial }}</span>
          <div>
            <h2>{{ session.user?.realName || session.user?.username }}</h2>
            <span class="profile-role">{{ display(session.user?.role) }}</span>
          </div>
        </div>
        <dl class="profile-details">
          <div><dt>用户名</dt><dd class="mono">{{ session.user?.username }}</dd></div>
          <div><dt>姓名</dt><dd>{{ session.user?.realName }}</dd></div>
          <div><dt>角色</dt><dd>{{ display(session.user?.role) }}</dd></div>
          <div>
            <dt>授权地块</dt>
            <dd class="mono">{{ session.user?.role === 'ADMIN' ? '全部地块' : display(session.user?.plotIds) }}</dd>
          </div>
        </dl>
      </section>

      <section class="panel section-card">
        <header class="section-heading">
          <div>
            <h2>修改密码</h2>
            <p>更新成功后将退出当前会话，需使用新密码重新登录。</p>
          </div>
        </header>
        <form class="profile-form" @submit.prevent="updatePassword">
          <label class="profile-field">
            <span>当前密码</span>
            <input v-model="oldPassword" type="password" required autocomplete="current-password" maxlength="64" />
          </label>
          <label class="profile-field">
            <span>新密码 <em>8–64 字符</em></span>
            <input v-model="newPassword" type="password" required autocomplete="new-password" minlength="8" maxlength="64" />
          </label>
          <label class="profile-field">
            <span>确认新密码</span>
            <input v-model="repeat" type="password" required autocomplete="new-password" minlength="8" maxlength="64" />
          </label>
          <p v-if="error" class="status-message error" role="alert">{{ error }}</p>
          <div class="profile-actions">
            <el-button type="primary" native-type="submit" :loading="busy">保存密码</el-button>
          </div>
        </form>
      </section>
    </div>
  </div>
</template>

<style scoped>
.profile-view {
  display: grid;
  gap: 18px;
}

.profile-grid {
  display: grid;
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.1fr);
  gap: 18px;
  align-items: start;
}

.profile-identity {
  display: flex;
  align-items: center;
  gap: 14px;
  padding-bottom: 18px;
  border-bottom: 1px solid var(--ds-hairline-soft);
}

.profile-avatar {
  width: 52px;
  height: 52px;
  border-radius: 999px;
  display: grid;
  place-items: center;
  background: var(--ds-accent-teal-soft);
  color: var(--ds-accent-teal);
  font-family: var(--ds-font-serif);
  font-size: 22px;
}

.profile-identity h2 {
  margin: 0 0 4px;
  font-family: var(--ds-font-serif);
  font-size: 22px;
  font-weight: 400;
  color: var(--ds-ink-primary);
}

.profile-role {
  display: inline-flex;
  padding: 2px 10px;
  border-radius: 999px;
  border: 1px solid var(--ds-accent-teal-border);
  color: var(--ds-accent-teal);
  font-size: 12px;
  font-weight: 500;
}

.profile-details {
  margin: 0;
}

.profile-details > div {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 0;
  border-bottom: 1px solid var(--ds-hairline-soft);
}

.profile-details > div:last-child {
  border-bottom: 0;
}

.profile-details dt {
  font-size: 13px;
  color: var(--ds-ink-tertiary);
}

.profile-details dd {
  margin: 0;
  font-size: 14px;
  color: var(--ds-ink-primary);
  text-align: right;
}

.profile-details dd.mono {
  font-family: var(--ds-font-mono);
  font-size: 13px;
}

.profile-form {
  display: grid;
  gap: 14px;
  max-width: 420px;
}

.profile-field {
  display: grid;
  gap: 6px;
}

.profile-field > span {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--ds-ink-secondary);
}

.profile-field em {
  font-style: normal;
  font-weight: 400;
  color: var(--ds-ink-tertiary);
  margin-left: 4px;
}

.profile-field input {
  height: 38px;
  padding: 0 12px;
  border-radius: 10px;
  border: 1px solid var(--ds-hairline);
  background: var(--ds-surface);
  color: var(--ds-ink-primary);
  font-size: 14px;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.profile-field input:focus {
  outline: none;
  border-color: var(--ds-accent-teal);
  box-shadow: 0 0 0 3px rgba(1, 106, 113, 0.1);
}

.profile-actions {
  padding-top: 4px;
}

@media (max-width: 900px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }
}
</style>
