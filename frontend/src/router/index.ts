import { createRouter, createWebHistory } from 'vue-router'
import { getMe } from '@/api'
import { getRole, getToken, setRole } from '@/utils/token'

const router = createRouter({
  history: createWebHistory(),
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
    return { name: getRole() === 'ADMIN' ? 'admin' : 'dashboard' }
  }
  if (requiresAuth && getRole() === 'ADMIN' && to.name !== 'admin') {
    return { name: 'admin' }
  }
  if (to.matched.some((record) => record.meta.requiresAdmin)) {
    try {
      const me = await getMe()
      setRole(me.role)
      if (me.role === 'ADMIN') return true
    } catch {
      return { name: 'login', query: { redirect: to.fullPath } }
    }
    return { name: 'dashboard' }
  }
  return true
})

export default router
