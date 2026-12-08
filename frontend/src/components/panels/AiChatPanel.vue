<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { aiApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { renderMarkdown } from '@/utils/markdown'

interface ChatMessage {
  id: number
  role: 'user' | 'assistant'
  content: string
}

const props = defineProps<{ modelName?: string }>()
const emit = defineEmits<{ 'open-config': [] }>()
const store = useLedgerStore()
const scrollRef = ref<HTMLDivElement | null>(null)
const input = ref('')
const sending = ref(false)
const conversationId = ref(aiApi.createConversationId())

let messageSeq = 1
let controller: AbortController | null = null

function greeting(): ChatMessage {
  return {
    id: ++messageSeq,
    role: 'assistant',
    content:
      '你好，我是 CountDiary 的校园记账助手。可以一句话记消费（如“中午二食堂麻辣烫18.5元”），也可以说“兼职赚了200元存进小金库”，还能问“这个月花了多少”“生活费还剩多少”。',
  }
}

const messages = ref<ChatMessage[]>([greeting()])
const isWelcome = computed(() => messages.value.length === 1)

function scrollToBottom(): void {
  void nextTick(() => {
    const element = scrollRef.value
    if (element) element.scrollTop = element.scrollHeight
  })
}

function resetConversation(): void {
  controller?.abort()
  controller = null
  sending.value = false
  conversationId.value = aiApi.createConversationId()
  messages.value = [greeting()]
  input.value = ''
}

function stop(): void {
  controller?.abort()
  controller = null
  sending.value = false
}

async function send(): Promise<void> {
  const text = input.value.trim()
  if (!text || sending.value) return

  input.value = ''
  messages.value.push({ id: ++messageSeq, role: 'user', content: text })
  messages.value.push({ id: ++messageSeq, role: 'assistant', content: '' })
  const assistantIndex = messages.value.length - 1
  sending.value = true
  controller = new AbortController()
  let recordRefreshed = false
  let vaultRefreshed = false
  scrollToBottom()

  let streamFailed = false
  await aiApi.chat(
    { conversationId: conversationId.value, message: text },
    {
      onText: (chunk) => {
        const target = messages.value[assistantIndex]
        if (!target) return
        target.content += chunk
        scrollToBottom()
      },
      onRefresh: (content) => {
        if (content === 'VAULT_UPDATED') vaultRefreshed = true
        else recordRefreshed = true
        void store.silentRefresh().catch(() => undefined)
      },
      onError: (error) => {
        streamFailed = true
        const target = messages.value[assistantIndex]
        if (target && !target.content) target.content = `抱歉，这次对话没有完成：${error.message}`
        ElMessage.error(error.message)
      },
    },
    controller.signal,
  )

  sending.value = false
  controller = null
  if (streamFailed) return
  if (vaultRefreshed && recordRefreshed) ElMessage.success('账单与小金库已同步')
  else if (vaultRefreshed) ElMessage.success('小金库已同步')
  else if (recordRefreshed) ElMessage.success('账单与月度统计已同步')
}
</script>

<template>
  <div class="ai-panel">
    <div class="ai-shell">
      <header class="ai-head">
        <div class="ai-head-main">
          <div class="ai-head-title">
            <h3>CountDiary</h3>
            <button
              type="button"
              class="ai-model-badge"
              :title="`当前模型：${props.modelName || '未配置'}，点击配置`"
              @click="emit('open-config')"
            >
              <span class="ai-model-dot" aria-hidden="true" />
              <span class="ai-model-name">{{ props.modelName || '未配置' }}</span>
            </button>
          </div>
        </div>
        <el-button
          type="primary"
          plain
          round
          size="small"
          class="ai-new-chat"
          @click="resetConversation"
        >
          <span class="ai-new-chat-plus" aria-hidden="true">+</span>
          新对话
        </el-button>
      </header>

      <div ref="scrollRef" class="ai-messages">
        <div v-if="isWelcome" class="ai-welcome">
          <span class="ai-welcome-kicker">AI 财务管家</span>
          <h3>今天想记点什么？</h3>
          <p>一句自然语言，记账、查账、问预算</p>
        </div>
        <template v-else>
          <div
            v-for="message in messages"
            :key="message.id"
            :class="['ai-message', `is-${message.role}`]"
          >
            <div v-if="message.role === 'user'" class="ai-bubble">
              <span class="ai-bubble-label">我</span>{{ message.content }}
            </div>
            <div v-else class="ai-bubble is-md">
              <span class="ai-bubble-label">AI</span>
              <div
                v-if="message.content"
                class="markdown-body ai-markdown"
                v-html="renderMarkdown(message.content)"
              ></div>
              <span v-else class="ai-typing">正在思考…</span>
            </div>
          </div>
        </template>
      </div>

      <footer class="ai-input">
        <div class="ai-composer">
          <el-input
            v-model="input"
            class="ai-composer-input"
            placeholder="和 AI 说一句话…"
            @keydown.enter.prevent="send"
          />
          <button
            type="button"
            class="ai-send"
            :disabled="!sending && !input.trim()"
            :aria-label="sending ? '停止' : '发送'"
            @click="sending ? stop() : send()"
          >
            <span v-if="sending" class="ai-stop-square" aria-hidden="true"></span>
            <svg
              v-else
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
              aria-hidden="true"
            >
              <path d="M12 19V5M5 12l7-7 7 7" />
            </svg>
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>

<style scoped>
.ai-panel {
  height: 100%;
  min-height: 0;
  display: flex;
  flex: 1;
  min-width: 0;
}

.ai-panel .ai-shell {
  width: 100%;
}
</style>
