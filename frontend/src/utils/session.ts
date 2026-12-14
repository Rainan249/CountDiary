import type { Router } from 'vue-router'
import { getActivePinia } from 'pinia'
import { useAiChatStore } from '@/stores/aiChat'
import { useLedgerStore } from '@/stores/ledger'
import { clearToken } from '@/utils/token'

/** 清空本地登录态与全部客户端会话状态（跨账号隔离） */
export function resetClientSession(): void {
  clearToken()
  if (!getActivePinia()) return
  useAiChatStore().reset()
  useLedgerStore().reset()
}

/** 先清除本地令牌并跳转登录页卸载鉴权视图，最后再清空 Pinia 状态以免触发登出竞态请求 */
export async function finalizeLogoutRedirect(router: Router): Promise<void> {
  clearToken()
  await router.replace({ name: 'login' }).catch(() => undefined)
  resetClientSession()
}
