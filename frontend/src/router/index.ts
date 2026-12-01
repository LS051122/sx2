import { createRouter, createWebHistory } from 'vue-router'
import ProjectHomeView from '../views/ProjectHomeView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      name: 'project-home',
      component: ProjectHomeView,
      meta: { title: '智慧农业综合管理平台' },
    },
  ],
})

router.afterEach((to) => {
  document.title = String(to.meta.title ?? '智慧农业综合管理平台')
})

export default router
