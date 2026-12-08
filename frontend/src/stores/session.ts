import { computed, shallowRef } from 'vue'
import { defineStore } from 'pinia'
import { authApi } from '../api/auth'
import type { Role, UserInfo } from '../api/auth'
import { sessionKey } from '../utils/request'

export const useSession = defineStore('session', () => {
  const user = shallowRef<UserInfo | null>(null)
  const authenticated = computed(() => user.value !== null)

  function allows(permission?: string, roles?: Role[]) {
    return !!user.value && (!permission || user.value.permissions.includes(permission))
      && (!roles || roles.includes(user.value.role))
  }

  function clear() {
    sessionStorage.removeItem(sessionKey)
    user.value = null
  }

  async function restore() {
    if (!user.value && sessionStorage.getItem(sessionKey)) user.value = await authApi.me()
    return authenticated.value
  }

  async function login(input: Parameters<typeof authApi.login>[0]) {
    const session = await authApi.login(input)
    sessionStorage.setItem(sessionKey, session.token)
    user.value = session.userInfo
  }

  async function logout() {
    await authApi.logout()
    clear()
  }

  return { user, authenticated, allows, clear, restore, login, logout }
})
