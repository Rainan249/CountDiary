<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { authApi } from '@/api'
import { useLedgerStore } from '@/stores/ledger'

const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()
const formRef = ref<FormInstance>()
const saving = ref(false)

const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
})

const me = computed(() => store.me)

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

watch(visible, (open) => {
  if (!open) return
  form.oldPassword = ''
  form.newPassword = ''
  form.confirmPassword = ''
  void nextTick(() => formRef.value?.clearValidate())
})

async function submit(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    await authApi.changePassword({
      oldPassword: form.oldPassword,
      newPassword: form.newPassword,
    })
    ElMessage.success('密码已更新')
    visible.value = false
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog v-model="visible" title="账号与修改密码" width="min(440px, 94vw)">
    <div v-if="me" class="account-summary">
      <span class="user-avatar account-avatar">{{ me.nickname.slice(0, 1) }}</span>
      <div>
        <strong>{{ me.nickname }}</strong>
        <p>
          {{ me.username }} ·
          {{ me.role === 'ADMIN' ? '管理员' : '学生' }} ·
          {{ me.status === 0 ? '已禁用' : '正常' }}
        </p>
        <p>
          注册于 {{ me.createdAt.slice(0, 10) }} · 最近活跃
          {{ me.lastActiveAt ?? '暂无记录' }}
        </p>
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

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">更新密码</el-button>
    </template>
  </el-dialog>
</template>
