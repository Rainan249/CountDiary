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
