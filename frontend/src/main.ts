import { createApp } from 'vue'
import { createPinia } from 'pinia'
import {
  ElButton, ElConfigProvider, ElDialog, ElDrawer, ElLoading, ElOption, ElPagination, ElSelect, ElTable, ElTableColumn, ElTag,
} from 'element-plus'
import 'element-plus/dist/index.css'
import './styles/design-tokens.css'
import App from './App.vue'
import router from './router'
import { useSession } from './stores/session'
import './style.css'

const app = createApp(App)
const pinia = createPinia()
app.use(pinia)
for (const component of [ElButton, ElConfigProvider, ElDialog, ElDrawer, ElLoading, ElOption,
  ElPagination, ElSelect, ElTable, ElTableColumn, ElTag]) {
  app.use(component)
}
app.use(router)
window.addEventListener('agri-session-expired', () => {
  useSession(pinia).clear()
  const current = router.currentRoute.value
  if (current.matched.length && !current.meta.public) {
    void router.replace({ path: '/login', query: { next: current.fullPath, expired: '1' } })
  }
})
app.mount('#app')
