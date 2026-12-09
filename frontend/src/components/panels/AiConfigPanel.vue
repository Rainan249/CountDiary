<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { fetchAvailableModels, getAiConfig, saveAiConfig } from '@/api'

const props = defineProps<{ active?: boolean }>()
const emit = defineEmits<{ close: []; saved: [] }>()

const formRef = ref<FormInstance>()
const loading = ref(false)
const saving = ref(false)
const fetchingModels = ref(false)
const hasApiKey = ref(false)
const modelOptions = ref<string[]>([])

interface AiConfigForm {
  baseUrl: string
  apiKey: string
  modelName: string
}

const configForm = ref<AiConfigForm>({
  baseUrl: '',
  apiKey: '',
  modelName: '',
})

interface AiPreset {
  label: string
  baseUrl: string
  apiKey?: string
}

const presets: AiPreset[] = [
  { label: '默认', baseUrl: 'https://magpie.icgy.me/v1', apiKey: 'cgy123...' },
  { label: 'DeepSeek', baseUrl: 'https://api.deepseek.com/v1' },
  { label: 'OpenRouter', baseUrl: 'https://openrouter.ai/api/v1' },
  { label: 'OpenAI', baseUrl: 'https://api.openai.com/v1' },
]

const PRESET_KEYS = new Set(
  presets.map((item) => item.apiKey).filter((key): key is string => Boolean(key)),
)

const rules: FormRules = {
  baseUrl: [
    { required: true, message: '请输入 API 地址', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        const trimmed = String(value ?? '').trim()
        if (!trimmed) {
          callback(new Error('请输入 API 地址'))
          return
        }
        if (trimmed.length > 255) {
          callback(new Error('API 地址最多 255 个字符'))
          return
        }
        try {
          const url = new URL(trimmed)
          if (url.protocol !== 'http:' && url.protocol !== 'https:') throw new Error('protocol')
          callback()
        } catch {
          callback(new Error('请输入合法的 HTTP(S) 地址'))
        }
      },
      trigger: 'blur',
    },
  ],
  apiKey: [
    { required: true, message: '请输入 API Key', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        const trimmed = String(value ?? '').trim()
        if (!trimmed) {
          callback(new Error('请输入 API Key'))
          return
        }
        if (trimmed.length > 255) {
          callback(new Error('API Key 最多 255 个字符'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  modelName: [
    { required: true, message: '请选择或输入模型名称', trigger: 'change' },
    {
      validator: (_rule, value, callback) => {
        const trimmed = String(value ?? '').trim()
        if (!trimmed) {
          callback(new Error('请选择或输入模型名称'))
          return
        }
        if (trimmed.length > 100) {
          callback(new Error('模型名称最多 100 个字符'))
          return
        }
        callback()
      },
      trigger: ['change', 'blur'],
    },
  ],
}

async function loadConfig(): Promise<void> {
  configForm.value.baseUrl = ''
  configForm.value.apiKey = ''
  configForm.value.modelName = ''
  hasApiKey.value = false
  modelOptions.value = []
  loading.value = true
  try {
    const config = await getAiConfig()
    configForm.value.baseUrl = config.baseUrl
    configForm.value.apiKey = config.apiKey
    configForm.value.modelName = config.modelName
    hasApiKey.value = config.hasApiKey
    modelOptions.value = config.modelName ? [config.modelName] : []
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    loading.value = false
  }
}

function applyPreset(preset: AiPreset): void {
  configForm.value.baseUrl = preset.baseUrl
  if (preset.apiKey) {
    configForm.value.apiKey = preset.apiKey
    configForm.value.modelName = ''
    modelOptions.value = []
    hasApiKey.value = false
    void nextTick(() => formRef.value?.clearValidate())
    void fetchModels()
    return
  }
  if (PRESET_KEYS.has(configForm.value.apiKey.trim())) {
    configForm.value.apiKey = ''
  }
}

async function fetchModels(): Promise<void> {
  const baseUrl = configForm.value.baseUrl.trim()
  const apiKey = configForm.value.apiKey.trim()
  if (!baseUrl || !apiKey) {
    ElMessage.warning('请先填写 API 地址和 API Key')
    return
  }
  fetchingModels.value = true
  try {
    const models = await fetchAvailableModels({ baseUrl, apiKey })
    modelOptions.value = models
    if (!configForm.value.modelName || !models.includes(configForm.value.modelName)) {
      configForm.value.modelName = models[0] ?? ''
    }
    if (models.length) ElMessage.success(`已获取 ${models.length} 个可用模型`)
    else ElMessage.warning('该服务商暂未返回可用模型')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    fetchingModels.value = false
  }
}

async function submit(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    await saveAiConfig({
      baseUrl: configForm.value.baseUrl.trim(),
      apiKey: configForm.value.apiKey.trim(),
      modelName: configForm.value.modelName.trim(),
    })
    ElMessage.success('AI 模型配置已保存')
    emit('saved')
    emit('close')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    saving.value = false
  }
}

watch(
  () => props.active,
  (active) => {
    if (!active) return
    void loadConfig().finally(() => {
      void nextTick(() => formRef.value?.clearValidate())
    })
  },
  { immediate: true },
)
</script>

<template>
  <div v-loading="loading" class="config-body">
    <div class="preset-row">
      <span class="preset-label">快捷预设</span>
      <button
        v-for="preset in presets"
        :key="preset.label"
        type="button"
        class="preset-pill"
        :class="{ 'is-active': configForm.baseUrl === preset.baseUrl }"
        @click="applyPreset(preset)"
      >
        {{ preset.label }}
      </button>
    </div>

    <el-form ref="formRef" :model="configForm" :rules="rules" label-position="top">
      <el-form-item label="API 地址（Base URL）" prop="baseUrl">
        <el-input
          v-model="configForm.baseUrl"
          :maxlength="255"
          placeholder="https://api.deepseek.com/v1"
        />
      </el-form-item>

      <el-form-item label="API Key" prop="apiKey">
        <el-input
          v-model="configForm.apiKey"
          type="password"
          show-password
          :maxlength="255"
          :placeholder="hasApiKey ? '已保存密钥，保持脱敏值即可沿用' : '请输入 API Key'"
        />
      </el-form-item>
      <p v-if="hasApiKey" class="config-hint">
        已保存的密钥会以脱敏形式回显；不修改将沿用原 Key。
      </p>

      <div class="model-row">
        <el-form-item label="模型选择" prop="modelName" class="model-item">
          <el-select
            v-model="configForm.modelName"
            filterable
            allow-create
            default-first-option
            :maxlength="100"
            placeholder="选择或手动输入模型名"
            style="width: 100%"
          >
            <el-option v-for="model in modelOptions" :key="model" :label="model" :value="model" />
          </el-select>
        </el-form-item>
        <el-button class="model-fetch" :loading="fetchingModels" @click="fetchModels">
          获取模型
        </el-button>
      </div>
    </el-form>

    <div class="panel-actions">
      <el-button @click="emit('close')">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存配置</el-button>
    </div>
  </div>
</template>

<style scoped>
.config-body {
  min-height: 220px;
}

.preset-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 18px;
}

.preset-label {
  font-size: 12px;
  color: var(--muted);
}

.preset-pill {
  padding: 5px 12px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  color: var(--ink-soft);
  font-family: inherit;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: background 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}

.preset-pill:hover {
  border-color: var(--brand-line);
  color: var(--brand);
}

.preset-pill.is-active {
  background: var(--brand-soft);
  border-color: var(--brand-line);
  color: var(--brand);
}

.config-hint {
  margin: -10px 0 16px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--muted);
}

.model-row {
  display: flex;
  align-items: flex-end;
  gap: 8px;
}

.model-item {
  flex: 1;
  min-width: 0;
}

.model-fetch {
  margin-bottom: 18px;
  flex-shrink: 0;
}
</style>
