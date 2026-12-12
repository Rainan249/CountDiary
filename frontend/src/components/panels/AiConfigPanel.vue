<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import {
  deleteAiConfig,
  fetchAvailableModels,
  getAiConfig,
  saveAiConfig,
  useDefaultAiConfig,
} from '@/api'
import { DOMESTIC_AI_PRESETS, type AiProviderPreset } from '@/constants/aiPresets'

const props = defineProps<{ active?: boolean }>()
const emit = defineEmits<{ close: []; saved: [] }>()

const formRef = ref<FormInstance>()
const loading = ref(false)
const saving = ref(false)
const clearing = ref(false)
const applyingDefault = ref(false)
const fetchingModels = ref(false)
const hasApiKey = ref(false)
const usingDefault = ref(false)
const defaultAvailable = ref(false)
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

const hasAnyActiveConfig = computed(() => hasApiKey.value || usingDefault.value)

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
  usingDefault.value = false
  defaultAvailable.value = false
  modelOptions.value = []
  loading.value = true
  try {
    const config = await getAiConfig()
    usingDefault.value = Boolean(config.usingDefault)
    defaultAvailable.value = Boolean(config.defaultAvailable)
    if (usingDefault.value) {
      hasApiKey.value = false
      configForm.value.baseUrl = ''
      configForm.value.apiKey = ''
      configForm.value.modelName = ''
      modelOptions.value = []
    } else {
      configForm.value.baseUrl = config.baseUrl
      configForm.value.apiKey = config.apiKey
      configForm.value.modelName = config.modelName
      hasApiKey.value = config.hasApiKey
      modelOptions.value = config.modelName ? [config.modelName] : []
    }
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

async function selectDefault(): Promise<void> {
  applyingDefault.value = true
  try {
    await useDefaultAiConfig()
    await loadConfig()
    void nextTick(() => formRef.value?.clearValidate())
    ElMessage.success('已选用系统默认 AI')
    emit('saved')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    applyingDefault.value = false
  }
}

async function clearConfig(): Promise<void> {
  try {
    await ElMessageBox.confirm(
      '清除后将停用当前 AI 配置（包括个人密钥或已选用的默认配置），确认清除？',
      '清除 AI 配置',
      { confirmButtonText: '确认清除', cancelButtonText: '取消', type: 'warning' },
    )
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    return
  }

  clearing.value = true
  try {
    await deleteAiConfig()
    await loadConfig()
    void nextTick(() => formRef.value?.clearValidate())
    ElMessage.success('已清除 AI 配置')
    emit('saved')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    clearing.value = false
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
    <div v-if="usingDefault" class="default-banner is-active">
      <div class="default-banner-copy">
        <strong>已选用系统默认 AI</strong>
        <p>由管理员统一提供，可直接进行 AI 记账与诊断；你也可以清除配置或改用个人密钥。</p>
      </div>
      <span class="default-active-tag">当前生效</span>
    </div>

    <div v-else class="default-banner">
      <div class="default-banner-copy">
        <strong>
          {{
            defaultAvailable
              ? hasApiKey
                ? '当前使用个人自定义配置'
                : '管理员已提供系统默认 AI'
              : '系统默认 AI 暂未启用'
          }}
        </strong>
        <p>
          {{
            defaultAvailable
              ? hasApiKey
                ? '可随时切换选用管理员提供的默认 AI。'
                : '当前未启用 AI，可一键选用系统默认配置，或在下方填写个人配置。'
              : '管理员尚未在管理中台配置或启用全站默认 AI；请等待管理员配置，或在下方填写个人密钥。'
          }}
        </p>
      </div>
      <el-button
        type="primary"
        plain
        size="small"
        :disabled="!defaultAvailable"
        :loading="applyingDefault"
        @click="selectDefault"
      >
        选用默认配置
      </el-button>
    </div>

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
          :placeholder="hasApiKey ? '已保存密钥，保持脱敏值即可沿用' : '请输入个人 API Key'"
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

    <div class="panel-actions config-actions">
      <el-button
        text
        type="danger"
        :disabled="!hasAnyActiveConfig"
        :loading="clearing"
        class="clear-btn"
        @click="clearConfig"
      >
        清除配置
      </el-button>
      <div class="config-actions-right">
        <el-button @click="emit('close')">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">
          {{ usingDefault ? '保存并改用个人配置' : '保存配置' }}
        </el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.config-body {
  min-height: 220px;
}

.default-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  margin-bottom: 16px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--surface-soft);
}

.default-banner.is-active {
  border-color: var(--brand-line);
  background: var(--brand-soft);
}

.default-banner-copy strong {
  display: block;
  font-size: 13px;
  color: var(--ink);
}

.default-banner.is-active .default-banner-copy strong {
  color: var(--brand-dark);
}

.default-banner-copy p {
  margin-top: 3px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--muted);
}

.default-active-tag {
  flex-shrink: 0;
  padding: 3px 10px;
  border-radius: 999px;
  background: var(--brand);
  color: #ffffff;
  font-size: 11px;
  font-weight: 600;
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

.config-actions {
  justify-content: space-between;
}

.config-actions-right {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}
</style>
