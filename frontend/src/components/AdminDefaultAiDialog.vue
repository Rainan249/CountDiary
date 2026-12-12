<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { adminApi } from '@/api'
import { DOMESTIC_AI_PRESETS, type AiProviderPreset } from '@/constants/aiPresets'

const visible = defineModel<boolean>({ default: false })
const emit = defineEmits<{ saved: [] }>()

const formRef = ref<FormInstance>()
const loading = ref(false)
const saving = ref(false)
const fetchingModels = ref(false)
const hasApiKey = ref(false)
const modelOptions = ref<string[]>([])

interface DefaultAiForm {
  enabled: boolean
  baseUrl: string
  apiKey: string
  modelName: string
}

const configForm = ref<DefaultAiForm>({
  enabled: false,
  baseUrl: '',
  apiKey: '',
  modelName: '',
})

const presets = DOMESTIC_AI_PRESETS

function applyPreset(preset: AiProviderPreset): void {
  configForm.value.baseUrl = preset.baseUrl
  const currentModel = configForm.value.modelName.trim()
  const isOtherPresetDefault = presets.some((item) => item.defaultModel === currentModel)
  if (!currentModel || isOtherPresetDefault) {
    configForm.value.modelName = preset.defaultModel
    if (!modelOptions.value.includes(preset.defaultModel)) {
      modelOptions.value = [preset.defaultModel, ...modelOptions.value]
    }
  }
}

const rules: FormRules = {
  baseUrl: [
    {
      validator: (_rule, value, callback) => {
        const trimmed = String(value ?? '').trim()
        if (!trimmed) {
          if (configForm.value.enabled) {
            callback(new Error('启用默认 AI 时请输入 API 地址'))
            return
          }
          callback()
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
    {
      validator: (_rule, value, callback) => {
        const trimmed = String(value ?? '').trim()
        if (!trimmed) {
          if (configForm.value.enabled) {
            callback(new Error('启用默认 AI 时请输入 API Key'))
            return
          }
          callback()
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
    {
      validator: (_rule, value, callback) => {
        const trimmed = String(value ?? '').trim()
        if (!trimmed) {
          if (configForm.value.enabled) {
            callback(new Error('启用默认 AI 时请选择或输入模型名称'))
            return
          }
          callback()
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
  loading.value = true
  try {
    const config = await adminApi.getDefaultAiConfig()
    configForm.value.enabled = config.enabled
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

async function fetchModels(): Promise<void> {
  const baseUrl = configForm.value.baseUrl.trim()
  const apiKey = configForm.value.apiKey.trim()
  if (!baseUrl || !apiKey) {
    ElMessage.warning('请先填写 API 地址和 API Key')
    return
  }
  fetchingModels.value = true
  try {
    const models = await adminApi.fetchDefaultAiModels({ baseUrl, apiKey })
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
    await adminApi.saveDefaultAiConfig({
      enabled: configForm.value.enabled,
      baseUrl: configForm.value.baseUrl.trim(),
      apiKey: configForm.value.apiKey.trim(),
      modelName: configForm.value.modelName.trim(),
    })
    ElMessage.success(configForm.value.enabled ? '全站默认 AI 配置已启用' : '已保存并停用全站默认 AI')
    emit('saved')
    visible.value = false
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    saving.value = false
  }
}

watch(
  () => configForm.value.enabled,
  () => {
    void nextTick(() => formRef.value?.clearValidate())
  },
)

watch(visible, (open) => {
  if (!open) return
  void loadConfig().finally(() => {
    void nextTick(() => formRef.value?.clearValidate())
  })
})
</script>

<template>
  <el-dialog
    v-model="visible"
    title="全站默认 AI 模型配置"
    width="min(560px, 94vw)"
    :close-on-click-modal="false"
  >
    <div v-loading="loading" class="ada-body">
      <div class="ada-switch-row">
        <div class="ada-switch-copy">
          <strong>启用全站默认 AI</strong>
          <p>开启后，未单独配置个人 Key 的学生可直接使用该默认模型；密钥加密存储在服务端，不会下发到学生端。</p>
        </div>
        <el-switch v-model="configForm.enabled" />
      </div>

      <div class="ada-preset-row">
        <span class="ada-preset-label">常见地址</span>
        <button
          v-for="preset in presets"
          :key="preset.label"
          type="button"
          class="ada-preset-pill"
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
            placeholder="https://api.openai.com/v1"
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
        <p v-if="hasApiKey" class="ada-hint">
          已保存的密钥以脱敏形式回显；若不修改则沿用原加密密钥。
        </p>

        <div class="ada-model-row">
          <el-form-item label="默认模型" prop="modelName" class="ada-model-item">
            <el-select
              v-model="configForm.modelName"
              filterable
              allow-create
              default-first-option
              :maxlength="100"
              placeholder="点击右侧获取模型，或手动输入模型名"
              style="width: 100%"
            >
              <el-option v-for="model in modelOptions" :key="model" :label="model" :value="model" />
            </el-select>
          </el-form-item>
          <el-button class="ada-model-fetch" :loading="fetchingModels" @click="fetchModels">
            获取模型
          </el-button>
        </div>
      </el-form>
    </div>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存默认配置</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.ada-body {
  min-height: 220px;
}

.ada-switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 14px;
  margin-bottom: 16px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--surface-soft);
}

.ada-switch-copy strong {
  display: block;
  font-size: 13px;
  color: var(--ink);
}

.ada-switch-copy p {
  margin-top: 3px;
  font-size: 11.5px;
  line-height: 1.5;
  color: var(--muted);
}

.ada-preset-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.ada-preset-label {
  font-size: 12px;
  color: var(--muted);
}

.ada-preset-pill {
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

.ada-preset-pill:hover {
  border-color: var(--brand-line);
  color: var(--brand);
}

.ada-preset-pill.is-active {
  background: var(--brand-soft);
  border-color: var(--brand-line);
  color: var(--brand);
}

.ada-hint {
  margin: -10px 0 14px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--muted);
}

.ada-model-row {
  display: flex;
  align-items: flex-end;
  gap: 8px;
}

.ada-model-item {
  flex: 1;
  min-width: 0;
}

.ada-model-fetch {
  margin-bottom: 18px;
  flex-shrink: 0;
}
</style>
