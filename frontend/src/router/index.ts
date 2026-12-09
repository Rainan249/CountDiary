import { createRouter, createWebHistory } from 'vue-router'
import { getMe } from '@/api'
import { getRole, getToken, setRole } from '@/utils/token'
import { resetClientSession } from '@/utils/session'

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    {
      path: '/',
      component: () => import('@/components/AppShell.vue'),
      meta: { requiresAuth: true },
      children: [
        { path: '', redirect: { name: 'dashboard' } },
        {
          path: 'dashboard',
          name: 'dashboard',
          component: () => import('@/views/DashboardView.vue'),
          meta: { title: '复盘看板' },
        },
        {
          path: 'records',
          name: 'records',
          component: () => import('@/views/RecordsView.vue'),
          meta: { title: '账单流水' },
        },
        {
          path: 'templates',
          name: 'templates',
          component: () => import('@/views/TemplatesView.vue'),
          meta: { title: '固定支出' },
        },
        {
          path: 'vault',
          name: 'vault',
          component: () => import('@/views/VaultView.vue'),
          meta: { title: '小金库' },
        },
        {
          path: 'assistant',
          name: 'assistant',
          component: () => import('@/views/AssistantView.vue'),
          meta: { title: 'AI 助手' },
        },
        {
          path: 'diagnosis',
          name: 'diagnosis',
          component: () => import('@/views/DiagnosisView.vue'),
          meta: { title: '月度诊断' },
        },
        {
          path: 'ai-config',
          name: 'ai-config',
          component: () => import('@/views/AiConfigView.vue'),
          meta: { title: 'AI 模型配置' },
        },
        {
          path: 'budget',
          name: 'budget',
          component: () => import('@/views/BudgetView.vue'),
          meta: { title: '生活费额度' },
        },
        {
          path: 'profile',
          name: 'profile',
          component: () => import('@/views/ProfileView.vue'),
          meta: { title: '个人中心' },
        },
        {
          path: 'admin',
          name: 'admin',
          component: () => import('@/views/AdminConsoleView.vue'),
          meta: { title: '管理中台', requiresAdmin: true },
        },
      ],
    },
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/LoginView.vue'),
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/',
    },
  ],
})

router.beforeEach(async (to) => {
  const requiresAuth = to.matched.some((record) => record.meta.requiresAuth)
  if (requiresAuth && !getToken()) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.name === 'login' && getToken()) {
    return { name: getRole() === 1 ? 'admin' : 'dashboard' }
  }
  if (requiresAuth && getRole() === 1 && to.name !== 'admin') {
    return { name: 'admin' }
  }
  if (to.matched.some((record) => record.meta.requiresAdmin)) {
    try {
      const me = await getMe()
      setRole(me.role)
      if (me.role === 1) return true
    } catch {
      resetClientSession()
      return { name: 'login', query: { redirect: to.fullPath } }
    }
    return { name: 'dashboard' }
  }
  return true
})

export default router
