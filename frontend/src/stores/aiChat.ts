import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { ElMessage } from 'element-plus'
import { aiApi, recordApi } from '@/api'
import type { RecordItem } from '@/types'
import { useLedgerStore } from '@/stores/ledger'

export interface AiChatMessage {
  id: number
  role: 'user' | 'assistant'
  content: string
  receipt?: RecordItem | null
}

export interface AiChatSession {
  id: number
  conversationId: string
  title: string
  messages: AiChatMessage[]
  createdAt: number
  updatedAt: number
}

interface PersistedChats {
  v: 1
  activeId: number
  sessions: AiChatSession[]
}

const LEGACY_STORAGE_KEY = 'countdiary_ai_chat_sessions_v1'
const MAX_RECORDS = 5
const MAX_MESSAGES = 80
const NEW_CHAT_TITLE = '新对话'
const GREETING =
  '你好，我是 CountDiary 的校园记账助手。可以一句话记消费（如“中午二食堂麻辣烫18.5元”），也可以说“兼职赚了200元存进小金库”，还能问“这个月花了多少”“生活费还剩多少”。'

function storageKeyForUser(userId: number): string {
  return `${LEGACY_STORAGE_KEY}:${userId}`
}

function clearLegacyStorage(): void {
  if (typeof localStorage === 'undefined') return
  try {
    localStorage.removeItem(LEGACY_STORAGE_KEY)
  } catch {
    // 隐私模式或存储不可用时忽略
  }
}

function hasUserMessage(session: AiChatSession): boolean {
  return session.messages.some((message) => message.role === 'user')
}

function truncateTitle(text: string): string {
  const value = text.replace(/\s+/g, ' ').trim()
  if (!value) return NEW_CHAT_TITLE
  return value.length > 24 ? `${value.slice(0, 24)}…` : value
}

export const useAiChatStore = defineStore('aiChat', () => {
  const sessions = ref<AiChatSession[]>([])
  const activeId = ref(0)
  const draft = ref('')
  const sending = ref(false)
  let sessionSeq = 0
  let messageSeq = 0
  let boundUserId: number | null = null
  let controller: AbortController | null = null
  let persistTimer: number | null = null

  const activeSession = computed(
    () => sessions.value.find((session) => session.id === activeId.value) ?? sessions.value[0] ?? null,
  )
  const messages = computed<AiChatMessage[]>(() => activeSession.value?.messages ?? [])
  const isWelcome = computed(() => !messages.value.some((message) => message.role === 'user'))
  /** 有用户消息的会话才算一次可回看的对话 */
  const historySessions = computed(() => sessions.value.filter(hasUserMessage))

  function greetingMessage(): AiChatMessage {
    return { id: ++messageSeq, role: 'assistant', content: GREETING }
  }

  function createSession(): AiChatSession {
    const now = Date.now()
    return {
      id: ++sessionSeq,
      conversationId: aiApi.createConversationId(),
      title: NEW_CHAT_TITLE,
      messages: [greetingMessage()],
      createdAt: now,
      updatedAt: now,
    }
  }

  /** 保留当前会话 + 最近 5 次有内容的对话 */
  function capSessions(): void {
    const keep: AiChatSession[] = []
    let records = 0
    for (const session of sessions.value) {
      const active = session.id === activeId.value
      if (hasUserMessage(session)) {
        if (active || records < MAX_RECORDS) {
          keep.push(session)
          records += 1
        }
      } else if (active) {
        keep.push(session)
      }
    }
    sessions.value = keep
  }

  function touchSession(session: AiChatSession): void {
    session.updatedAt = Date.now()
    const index = sessions.value.findIndex((item) => item.id === session.id)
    if (index > 0) {
      sessions.value.splice(index, 1)
      sessions.value.unshift(session)
    }
    capSessions()
  }

  function trimMessages(session: AiChatSession): void {
    if (session.messages.length > MAX_MESSAGES) {
      session.messages.splice(0, session.messages.length - MAX_MESSAGES)
    }
  }

  function cancelPersistTimer(): void {
    if (persistTimer !== null) {
      window.clearTimeout(persistTimer)
      persistTimer = null
    }
  }

  function persistNow(): void {
    cancelPersistTimer()
    if (typeof localStorage === 'undefined' || boundUserId === null) return
    try {
      const data: PersistedChats = {
        v: 1,
        activeId: activeId.value,
        sessions: sessions.value,
      }
      localStorage.setItem(storageKeyForUser(boundUserId), JSON.stringify(data))
    } catch {
      // 隐私模式或空间不足时忽略，页面内仍可正常使用
    }
  }

  function schedulePersist(): void {
    if (boundUserId === null || persistTimer !== null) return
    persistTimer = window.setTimeout(() => {
      persistTimer = null
      persistNow()
    }, 400)
  }

  function sanitizeSession(value: unknown): AiChatSession | null {
    if (!value || typeof value !== 'object') return null
    const source = value as Partial<AiChatSession>
    if (
      typeof source.id !== 'number' ||
      typeof source.conversationId !== 'string' ||
      !Array.isArray(source.messages)
    ) {
      return null
    }

    const restoredMessages: AiChatMessage[] = []
    for (const item of source.messages) {
      if (!item || typeof item !== 'object') continue
      const message = item as Partial<AiChatMessage>
      if (
        typeof message.id !== 'number' ||
        (message.role !== 'user' && message.role !== 'assistant') ||
        typeof message.content !== 'string'
      ) {
        continue
      }
      // 上次刷新时还在生成的空占位没有继续意义，直接丢弃
      if (message.role === 'assistant' && !message.content) continue
      const restoredMsg: AiChatMessage = {
        id: message.id,
        role: message.role,
        content: message.content,
      }
      if (
        message.receipt &&
        typeof message.receipt === 'object' &&
        typeof message.receipt.id === 'number' &&
        typeof message.receipt.amount === 'number' &&
        typeof message.receipt.categoryName === 'string'
      ) {
        restoredMsg.receipt = message.receipt
      }
      restoredMessages.push(restoredMsg)
    }

    if (restoredMessages.length) {
      messageSeq = Math.max(messageSeq, ...restoredMessages.map((message) => message.id))
    } else {
      restoredMessages.push(greetingMessage())
    }

    const createdAt = typeof source.createdAt === 'number' ? source.createdAt : Date.now()
    const updatedAt = typeof source.updatedAt === 'number' ? source.updatedAt : createdAt
    return {
      id: source.id,
      conversationId: source.conversationId,
      title:
        typeof source.title === 'string' && source.title.trim()
          ? source.title
          : NEW_CHAT_TITLE,
      messages: restoredMessages,
      createdAt,
      updatedAt,
    }
  }

  function bootstrap(shouldPersist = true): void {
    sessionSeq = 0
    messageSeq = 0
    const session = createSession()
    sessions.value = [session]
    activeId.value = session.id
    if (shouldPersist) persistNow()
  }

  function loadForUser(userId: number): void {
    clearLegacyStorage()
    if (typeof localStorage === 'undefined') {
      bootstrap(false)
      return
    }
    try {
      const raw = localStorage.getItem(storageKeyForUser(userId))
      if (raw) {
        const data = JSON.parse(raw) as PersistedChats
        if (data && data.v === 1 && Array.isArray(data.sessions)) {
          sessionSeq = 0
          messageSeq = 0
          const restored: AiChatSession[] = []
          for (const item of data.sessions) {
            const session = sanitizeSession(item)
            if (session) restored.push(session)
          }
          if (restored.length) {
            const first = restored[0]
            if (!first) {
              bootstrap(true)
              return
            }
            sessions.value = restored
            sessionSeq = Math.max(0, ...restored.map((session) => session.id))
            const active = restored.find((session) => session.id === data.activeId)
            activeId.value = active ? active.id : first.id
            capSessions()
            return
          }
        }
      }
    } catch {
      // 缓存损坏时重建
    }
    bootstrap(true)
  }

  function stop(): void {
    controller?.abort()
    controller = null
    sending.value = false
    const current = activeSession.value
    if (current) {
      const last = current.messages[current.messages.length - 1]
      if (last && last.role === 'assistant' && !last.content) {
        last.content = '已停止生成。'
      }
    }
    persistNow()
  }

  function reset(): void {
    controller?.abort()
    controller = null
    sending.value = false
    cancelPersistTimer()
    boundUserId = null
    draft.value = ''
    clearLegacyStorage()
    bootstrap(false)
  }

  function bindUser(userId: number | null): void {
    clearLegacyStorage()
    if (userId === null) {
      reset()
      return
    }
    if (boundUserId === userId && sessions.value.length > 0) return
    controller?.abort()
    controller = null
    sending.value = false
    cancelPersistTimer()
    boundUserId = userId
    draft.value = ''
    loadForUser(userId)
  }

  async function send(): Promise<void> {
    const text = draft.value.trim()
    if (!text || sending.value) return
    const session = activeSession.value
    if (!session) return

    const firstUser = !hasUserMessage(session)
    draft.value = ''
    session.messages.push({ id: ++messageSeq, role: 'user', content: text })
    if (firstUser) session.title = truncateTitle(text)
    const assistant: AiChatMessage = { id: ++messageSeq, role: 'assistant', content: '' }
    session.messages.push(assistant)
    trimMessages(session)
    touchSession(session)

    sending.value = true
    const localController = new AbortController()
    controller = localController
    const sessionId = session.id
    const assistantId = assistant.id
    const ledger = useLedgerStore()
    if (boundUserId === null && ledger.me?.id) {
      boundUserId = ledger.me.id
    }
    let recordRefreshed = false
    let receiptAttached = false
    let vaultRefreshed = false
    let streamFailed = false
    schedulePersist()

    await aiApi.chat(
      { conversationId: session.conversationId, message: text },
      {
        onText: (chunk) => {
          if (localController.signal.aborted) return
          const targetSession = sessions.value.find((item) => item.id === sessionId)
          const targetMessage = targetSession?.messages.find((item) => item.id === assistantId)
          if (!targetSession || !targetMessage) return
          targetMessage.content += chunk
          targetSession.updatedAt = Date.now()
          schedulePersist()
        },
        onReceipt: (record) => {
          if (localController.signal.aborted) return
          recordRefreshed = true
          receiptAttached = true
          const targetSession = sessions.value.find((item) => item.id === sessionId)
          const targetMessage = targetSession?.messages.find((item) => item.id === assistantId)
          if (targetSession && targetMessage) {
            targetMessage.receipt = record
            targetSession.updatedAt = Date.now()
            schedulePersist()
          }
        },
        onRefresh: (content) => {
          if (localController.signal.aborted) return
          if (content === 'VAULT_UPDATED') {
            vaultRefreshed = true
          } else {
            recordRefreshed = true
            if (!receiptAttached) {
              void recordApi
                .list({ page: 1, size: 1 })
                .then((res) => {
                  const latest = res.list[0]
                  if (!latest) return
                  const targetSession = sessions.value.find((item) => item.id === sessionId)
                  const targetMessage = targetSession?.messages.find((item) => item.id === assistantId)
                  if (targetSession && targetMessage && !targetMessage.receipt) {
                    targetMessage.receipt = latest
                    schedulePersist()
                  }
                })
                .catch(() => undefined)
            }
          }
          void ledger.silentRefresh().catch(() => undefined)
        },
        onError: (error) => {
          if (localController.signal.aborted) return
          streamFailed = true
          const targetSession = sessions.value.find((item) => item.id === sessionId)
          const targetMessage = targetSession?.messages.find((item) => item.id === assistantId)
          if (targetMessage && !targetMessage.content) {
            targetMessage.content = `抱歉，这次对话没有完成：${error.message}`
          }
          ElMessage.error(error.message)
        },
      },
      localController.signal,
    )

    if (controller === localController) {
      controller = null
      sending.value = false
    }
    if (localController.signal.aborted) {
      return
    }
    if (!streamFailed) {
      const targetSession = sessions.value.find((item) => item.id === sessionId)
      const targetMessage = targetSession?.messages.find((item) => item.id === assistantId)
      if (targetMessage && !targetMessage.content.trim()) {
        const emptyReplyMessage = 'AI 响应中断或未返回内容，请稍后重试'
        targetMessage.content = emptyReplyMessage
        ElMessage.error(emptyReplyMessage)
        persistNow()
        return
      }
    }
    if (streamFailed) {
      persistNow()
      return
    }
    if (vaultRefreshed && recordRefreshed) ElMessage.success('账单与小金库已同步')
    else if (vaultRefreshed) ElMessage.success('小金库已同步')
    else if (recordRefreshed) ElMessage.success('账单与月度统计已同步')
    persistNow()
  }

  function newConversation(): void {
    if (sending.value) stop()
    draft.value = ''
    const current = activeSession.value
    if (current && !hasUserMessage(current)) {
      current.title = NEW_CHAT_TITLE
      current.conversationId = aiApi.createConversationId()
      current.messages = [greetingMessage()]
      current.updatedAt = Date.now()
      persistNow()
      return
    }
    const session = createSession()
    sessions.value.unshift(session)
    activeId.value = session.id
    capSessions()
    persistNow()
  }

  function selectSession(id: number): void {
    if (id === activeId.value) return
    const target = sessions.value.find((session) => session.id === id)
    if (!target) return
    if (sending.value) stop()
    activeId.value = id
    draft.value = ''
    touchSession(target)
    persistNow()
  }

  bootstrap(false)

  return {
    sessions,
    activeId,
    activeSession,
    messages,
    isWelcome,
    historySessions,
    draft,
    sending,
    send,
    stop,
    reset,
    bindUser,
    newConversation,
    selectSession,
  }
})
