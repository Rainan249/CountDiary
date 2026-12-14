<script setup lang="ts">
import { nextTick, onMounted, ref, watch } from 'vue'
import { ElMessageBox } from 'element-plus'
import { useAiChatStore } from '@/stores/aiChat'
import { pad2 } from '@/utils/date'
import { renderMarkdown } from '@/utils/markdown'
import ReceiptCard from '@/components/ReceiptCard.vue'

const props = withDefaults(
  defineProps<{ modelName?: string; configured?: boolean; usingDefault?: boolean }>(),
  { configured: false, usingDefault: false },
)
const emit = defineEmits<{ 'open-config': [] }>()
const chat = useAiChatStore()
const scrollRef = ref<HTMLDivElement | null>(null)

const QUICK_PROMPTS = [
  '本周的支出',
  '本月的支出',
  '本月预算还剩多少',
  '中午二食堂麻辣烫花了 18.5 元',
  '兼职赚了 200 元存进小金库',
]

function applyPrompt(text: string): void {
  if (chat.sending) return
  chat.draft = text
}

function onInputEnter(event: Event | KeyboardEvent): void {
  const keyboardEvent = event as KeyboardEvent
  if (keyboardEvent.isComposing || keyboardEvent.keyCode === 229) return
  keyboardEvent.preventDefault()
  requestSend()
}

function requestSend(): void {
  if (!chat.draft.trim() || chat.sending) return
  if (!props.configured) {
    void ElMessageBox.confirm(
      '当前还没有可用的 AI 配置，请先填写 API 地址、API Key 和模型名称。',
      '未配置 AI 模型',
      { confirmButtonText: '去配置', cancelButtonText: '稍后', type: 'warning' },
    )
      .then(() => {
        emit('open-config')
      })
      .catch(() => undefined)
    return
  }
  void chat.send()
}

function scrollToBottom(): void {
  void nextTick(() => {
    const element = scrollRef.value
    if (element) element.scrollTop = element.scrollHeight
  })
}

function formatSessionTime(timestamp: number): string {
  const date = new Date(timestamp)
  return `${pad2(date.getMonth() + 1)}-${pad2(date.getDate())} ${pad2(date.getHours())}:${pad2(date.getMinutes())}`
}

function handleSelectSession(command: string | number | object): void {
  if (typeof command === 'number' || typeof command === 'string') {
    chat.selectSession(Number(command))
  }
}

onMounted(scrollToBottom)

watch(
  () => [
    chat.activeId,
    chat.messages.length,
    chat.messages[chat.messages.length - 1]?.content.length ?? 0,
  ],
  () => scrollToBottom(),
)
</script>

<template>
  <div class="ai-panel">
    <div class="ai-shell">
      <header class="ai-head">
        <div class="ai-head-main">
          <div class="ai-head-title">
            <span class="ai-head-dot" aria-hidden="true" />
            <h3>CountDiary · AI 手账助手</h3>
            <button
              v-if="!props.usingDefault"
              type="button"
              class="ai-model-badge"
              :title="
                props.configured
                  ? `当前模型：${props.modelName || '未配置'}，点击配置`
                  : '尚未配置 AI 模型，点击配置'
              "
              @click="emit('open-config')"
            >
              <span
                class="ai-model-dot"
                :class="{ 'is-off': !props.configured }"
                aria-hidden="true"
              />
              <span class="ai-model-name">
                {{ props.configured ? props.modelName || '未配置' : '未配置' }}
              </span>
            </button>
          </div>
        </div>
        <div class="ai-head-actions">
          <el-dropdown
            v-if="chat.historySessions.length > 0"
            trigger="click"
            placement="bottom-end"
            popper-class="ai-history-popper"
            @command="handleSelectSession"
          >
            <button
              type="button"
              class="ai-history-btn"
              title="最近对话"
              aria-label="最近对话"
            >
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.7"
                stroke-linecap="round"
                stroke-linejoin="round"
                aria-hidden="true"
              >
                <circle cx="12" cy="12" r="8.5" />
                <path d="M12 7.5V12l3 2" />
              </svg>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-for="session in chat.historySessions"
                  :key="session.id"
                  :command="session.id"
                  class="ai-history-option"
                >
                  <span
                    class="ai-history-dot"
                    :class="{ 'is-active': session.id === chat.activeId }"
                    aria-hidden="true"
                  />
                  <span class="ai-history-title">{{ session.title }}</span>
                  <span class="ai-history-time">{{ formatSessionTime(session.updatedAt) }}</span>
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <el-button
            type="primary"
            plain
            round
            size="small"
            class="ai-new-chat"
            @click="chat.newConversation()"
          >
            <span class="ai-new-chat-plus" aria-hidden="true">+</span>
            新对话
          </el-button>
        </div>
      </header>

      <div ref="scrollRef" class="ai-messages">
        <div v-if="chat.isWelcome" class="ai-welcome">
          <span class="ai-welcome-kicker">COUNTDIARY · AI 手账管家</span>
          <h3>今天想记点什么？</h3>
          <p>一句自然语言，帮你记账、查预算、存小金库</p>
          <div class="ai-welcome-prompts">
            <button
              v-for="prompt in QUICK_PROMPTS"
              :key="prompt"
              type="button"
              class="ai-prompt-chip"
              @click="applyPrompt(prompt)"
            >
              {{ prompt }}
            </button>
          </div>
        </div>
        <template v-else>
          <div
            v-for="message in chat.messages"
            :key="message.id"
            :class="['ai-message', `is-${message.role}`]"
          >
            <div v-if="message.role === 'user'" class="ai-bubble">
              {{ message.content }}
            </div>
            <div v-else class="ai-bubble is-md">
              <div class="ai-bubble-head">
                <span class="ai-bubble-label">✦ 记账小管家</span>
                <span v-if="message.receipt" class="ai-bubble-stamp">✓ 已记入账本</span>
              </div>
              <div
                v-if="message.content"
                class="markdown-body ai-markdown"
                v-html="renderMarkdown(message.content)"
              ></div>
              <span v-else class="ai-typing">正在手账本里翻找与整理…</span>
              <div v-if="message.receipt" class="ai-receipt-slot">
                <ReceiptCard :record="message.receipt" />
              </div>
            </div>
          </div>
        </template>
      </div>

      <footer class="ai-input">
        <div v-if="!chat.isWelcome" class="ai-quick-row">
          <button
            v-for="prompt in QUICK_PROMPTS.slice(0, 3)"
            :key="prompt"
            type="button"
            class="ai-quick-pill"
            @click="applyPrompt(prompt)"
          >
            {{ prompt }}
          </button>
        </div>
        <div class="ai-composer">
          <el-input
            v-model="chat.draft"
            class="ai-composer-input"
            :maxlength="2000"
            placeholder="和 AI 说一句话…"
            @keydown.enter="onInputEnter"
          />
          <button
            type="button"
            class="ai-send"
            :disabled="!chat.sending && !chat.draft.trim()"
            :aria-label="chat.sending ? '停止' : '发送'"
            @click="chat.sending ? chat.stop() : requestSend()"
          >
            <span v-if="chat.sending" class="ai-stop-square" aria-hidden="true"></span>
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

.ai-receipt-slot {
  margin-top: 10px;
  padding-bottom: 10px;
}
</style>
