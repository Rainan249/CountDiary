<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { authApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'
import { resetClientSession } from '@/utils/session'

const props = defineProps<{ active?: boolean }>()
const emit = defineEmits<{ close: [] }>()
const store = useLedgerStore()
const router = useRouter()
const formRef = ref<FormInstance>()
const saving = ref(false)

const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
})

const me = computed(() => store.me)
const achievements = computed(() => store.achievements)
const streakDays = computed(() => store.achievements?.streakDays ?? me.value?.streakDays ?? 0)
const activeDays = computed(() => store.achievements?.activeDays ?? me.value?.activeDays ?? 0)
const unlockedCount = computed(
  () => achievements.value?.badges.filter((badge) => badge.unlocked).length ?? 0,
)

const rules: FormRules = {
  oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度 6-20 位', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value === form.oldPassword) callback(new Error('新密码不能与当前密码相同'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.newPassword) callback(new Error('两次输入的新密码不一致'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
}

watch(
  () => props.active,
  (active) => {
    if (!active) return
    form.oldPassword = ''
    form.newPassword = ''
    form.confirmPassword = ''
    void nextTick(() => formRef.value?.clearValidate())
  },
  { immediate: true },
)

async function submit(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    await authApi.changePassword({
      oldPassword: form.oldPassword,
      newPassword: form.newPassword,
    })
    emit('close')
    resetClientSession()
    ElMessage.success('密码已修改，请使用新密码重新登录')
    void router.replace({ name: 'login' })
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="account-panel">
    <div v-if="me" class="account-summary">
      <span class="user-avatar account-avatar">{{ me.nickname.slice(0, 1) }}</span>
      <div>
        <strong>{{ me.nickname }}</strong>
        <p>
          {{ me.username }} ·
          {{ me.role === 1 ? '管理员' : '学生' }} ·
          {{ me.status === 0 ? '已禁用' : '正常' }}
        </p>
        <p>
          注册于 {{ me.createdAt.slice(0, 10) }} · 最近活跃
          {{ me.lastActiveAt ?? '暂无记录' }}
        </p>
        <p>
          连续记账 <strong>{{ streakDays }} 天</strong> · 累计活跃
          {{ activeDays }} 天
        </p>
      </div>
    </div>

    <div v-if="achievements" class="account-badges">
      <div class="account-badges-head">
        <strong>成就徽章</strong>
        <span>已解锁 {{ unlockedCount }} / {{ achievements.badges.length }}</span>
      </div>
      <div class="account-badge-list">
        <span
          v-for="badge in achievements.badges"
          :key="badge.code"
          class="account-badge"
          :class="{ 'is-unlocked': badge.unlocked }"
          :title="badge.description"
        >
          <span class="account-badge-mark" aria-hidden="true">{{ badge.unlocked ? '★' : '☆' }}</span>
          {{ badge.name }}
        </span>
      </div>
    </div>

    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item label="当前密码" prop="oldPassword">
        <el-input
          v-model="form.oldPassword"
          type="password"
          show-password
          placeholder="输入当前登录密码"
        />
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <el-input
          v-model="form.newPassword"
          type="password"
          show-password
          placeholder="6-20 位新密码"
        />
      </el-form-item>
      <el-form-item label="确认新密码" prop="confirmPassword">
        <el-input
          v-model="form.confirmPassword"
          type="password"
          show-password
          placeholder="再次输入新密码"
        />
      </el-form-item>
    </el-form>

    <div class="panel-actions">
      <el-button @click="emit('close')">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">更新密码</el-button>
    </div>
  </div>
</template>

<style scoped>
.account-badges {
  margin: 4px 0 18px;
  padding: 14px 16px;
  border: 1px solid var(--line-soft);
  border-radius: 12px;
  background: var(--surface-soft);
}

.account-badges-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
  font-size: 12.5px;
  color: var(--muted);
}

.account-badges-head strong {
  color: var(--ink);
  font-weight: 600;
}

.account-badge-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.account-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 9px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  color: var(--muted-soft);
  font-size: 11.5px;
}

.account-badge.is-unlocked {
  border-color: rgba(200, 169, 107, 0.5);
  background: linear-gradient(135deg, #fffaf0, #fdf3df);
  color: #8c672c;
  font-weight: 600;
}

.account-badge-mark {
  font-size: 11px;
}
</style>
