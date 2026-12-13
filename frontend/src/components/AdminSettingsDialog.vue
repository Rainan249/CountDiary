<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { useRouter } from 'vue-router'
import { authApi, logout as logoutApi } from '@/api'
import type { AdminSortField } from '@/types'
import { useLedgerStore } from '@/stores/ledger'
import { resetClientSession } from '@/utils/session'
import {
  ADMIN_PAGE_SIZE_OPTIONS,
  ADMIN_REFRESH_OPTIONS,
  adminPrefs,
  loadAdminPrefs,
  saveAdminPrefs,
} from '@/utils/adminPrefs'
import type { AdminPageSize, AdminPrefs, AdminRefreshSeconds } from '@/utils/adminPrefs'
import AccountDialog from '@/components/AccountDialog.vue'
import AdminDefaultAiDialog from '@/components/AdminDefaultAiDialog.vue'

const visible = defineModel<boolean>({ default: false })
const store = useLedgerStore()
const router = useRouter()
const accountOpen = ref(false)
const defaultAiOpen = ref(false)
const savingProfile = ref(false)
const profileRef = ref<FormInstance>()

const me = computed(() => store.me)
const roleText = computed(() => (me.value?.role === 1 ? '管理员' : '学生'))
const statusText = computed(() => (me.value?.status === 0 ? '已禁用' : '正常'))
const lastActiveText = computed(() => me.value?.lastActiveAt ?? '暂无活跃记录')
const createdAtText = computed(() => me.value?.createdAt?.slice(0, 10) ?? '—')

const profile = reactive({ nickname: '' })
const profileRules: FormRules = {
  nickname: [
    { required: true, message: '请输入昵称', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        const trimmed = String(value ?? '').trim()
        if (!trimmed) callback(new Error('昵称不能为空白字符'))
        else if (trimmed.length > 32) callback(new Error('昵称最多 32 个字符'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
}

const prefs = reactive<AdminPrefs>({ ...adminPrefs })

const sortOptions: Array<{ value: AdminSortField; label: string }> = [
  { value: 'lastActiveAt', label: '最近活跃' },
  { value: 'activeDays', label: '累计活跃' },
  { value: 'streakDays', label: '连续记账' },
]

const pageSizeOptions: Array<{ value: AdminPageSize; label: string }> =
  ADMIN_PAGE_SIZE_OPTIONS.map((value) => ({ value, label: `${value} 条/页` }))

const refreshOptions: Array<{ value: AdminRefreshSeconds; label: string }> = ADMIN_REFRESH_OPTIONS

watch(visible, (open) => {
  if (!open) return
  loadAdminPrefs()
  profile.nickname = me.value?.nickname ?? ''
  Object.assign(prefs, adminPrefs)
  void nextTick(() => profileRef.value?.clearValidate())
})

async function saveProfile(): Promise<void> {
  const valid = await profileRef.value?.validate().catch(() => false)
  if (!valid) return

  savingProfile.value = true
  try {
    const updated = await authApi.updateProfile({ nickname: profile.nickname.trim() })
    if (store.me) {
      store.me.nickname = updated.nickname
    }
    profile.nickname = updated.nickname
    ElMessage.success('昵称已更新')
  } catch {
    // 错误提示由全局响应拦截器统一弹出
  } finally {
    savingProfile.value = false
  }
}

function savePrefs(): void {
  saveAdminPrefs(prefs)
  ElMessage.success('管理偏好已保存')
}

async function logout(): Promise<void> {
  try {
    await ElMessageBox.confirm('确认退出当前管理员账号？', '退出登录', {
      confirmButtonText: '退出登录',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    return
  }
  await logoutApi().catch(() => undefined)
  resetClientSession()
  visible.value = false
  ElMessage.success('已退出登录')
  void router.push({ name: 'login' })
}
</script>

<template>
  <el-dialog
    v-model="visible"
    title="管理员设置"
    width="min(580px, 94vw)"
    class="admin-settings-dialog"
    :close-on-click-modal="false"
  >
    <div class="as-profile">
      <span class="as-avatar">{{ me?.nickname?.slice(0, 1) ?? '管' }}</span>
      <div class="as-profile-copy">
        <div class="as-profile-name">
          {{ me?.nickname ?? '管理员' }}
          <span class="as-role">{{ roleText }}</span>
          <span class="as-status" :class="{ 'is-off': me?.status === 0 }">{{ statusText }}</span>
        </div>
        <p>@{{ me?.username ?? '—' }}</p>
        <p class="as-meta">
          注册 {{ createdAtText }}
          <span aria-hidden="true">·</span>
          最近活跃 {{ lastActiveText }}
        </p>
      </div>
    </div>

    <section class="as-section">
      <header class="as-section-head">
        <h3>账号资料</h3>
      </header>
      <el-form ref="profileRef" :model="profile" :rules="profileRules" label-position="top">
        <el-form-item label="管理员昵称" prop="nickname">
          <div class="as-inline">
            <el-input
              v-model="profile.nickname"
              maxlength="32"
              placeholder="1-32 个字符"
              @keyup.enter="saveProfile"
            />
            <el-button type="primary" :loading="savingProfile" @click="saveProfile">
              保存昵称
            </el-button>
          </div>
        </el-form-item>
      </el-form>
    </section>

    <section class="as-section">
      <header class="as-section-head">
        <h3>账号安全</h3>
      </header>
      <div class="as-row">
        <div class="as-row-copy">
          <strong>登录密码</strong>
          <p>修改后请使用新密码重新登录</p>
        </div>
        <el-button @click="accountOpen = true">修改密码</el-button>
      </div>
    </section>

    <section class="as-section">
      <header class="as-section-head">
        <h3>全站默认 AI</h3>
      </header>
      <div class="as-row">
        <div class="as-row-copy">
          <strong>统一默认 AI 模型</strong>
          <p>配置对未设个人密钥的学生生效的默认节点、密钥与模型</p>
        </div>
        <el-button @click="defaultAiOpen = true">配置默认 AI</el-button>
      </div>
    </section>

    <section class="as-section">
      <header class="as-section-head">
        <h3>管理偏好</h3>
      </header>
      <div class="as-pref-grid">
        <label class="as-field">
          默认每页条数
          <el-select v-model="prefs.pageSize">
            <el-option
              v-for="option in pageSizeOptions"
              :key="option.value"
              :value="option.value"
              :label="option.label"
            />
          </el-select>
        </label>
        <label class="as-field">
          默认排序
          <el-select v-model="prefs.sortBy">
            <el-option
              v-for="option in sortOptions"
              :key="option.value"
              :value="option.value"
              :label="option.label"
            />
          </el-select>
        </label>
        <label class="as-field">
          排序方向
          <el-radio-group v-model="prefs.sortOrder" class="as-order">
            <el-radio-button value="desc">降序</el-radio-button>
            <el-radio-button value="asc">升序</el-radio-button>
          </el-radio-group>
        </label>
        <label class="as-field">
          自动刷新
          <el-select v-model="prefs.autoRefreshSeconds">
            <el-option
              v-for="option in refreshOptions"
              :key="option.value"
              :value="option.value"
              :label="option.label"
            />
          </el-select>
        </label>
      </div>
      <div class="as-pref-actions">
        <el-button type="primary" plain @click="savePrefs">保存偏好</el-button>
      </div>
    </section>

    <template #footer>
      <el-button text type="danger" class="as-logout" @click="logout">退出登录</el-button>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>

  <AccountDialog v-model="accountOpen" />
  <AdminDefaultAiDialog v-model="defaultAiOpen" />
</template>

<style scoped>
.as-profile {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px;
  margin-bottom: 18px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--surface-soft);
}

.as-avatar {
  width: 46px;
  height: 46px;
  flex-shrink: 0;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: var(--btn-primary-ink);
  background: var(--btn-primary-bg);
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 600;
}

.as-profile-copy {
  min-width: 0;
}

.as-profile-name {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
  color: var(--ink);
  font-size: 14px;
  font-weight: 600;
}

.as-role,
.as-status {
  padding: 1px 7px;
  border-radius: 999px;
  font-size: 9.5px;
  font-weight: 500;
  line-height: 1.7;
}

.as-role {
  border: 1px solid var(--brand-line);
  background: var(--brand-soft);
  color: var(--brand-dark);
}

.as-status {
  border: 1px solid var(--brand-line);
  background: var(--success-soft);
  color: var(--success);
}

.as-status.is-off {
  border-color: rgba(180, 83, 60, 0.34);
  background: var(--danger-soft);
  color: var(--danger);
}

.as-profile-copy > p {
  margin-top: 3px;
  font-size: 11.5px;
  color: var(--muted);
}

.as-profile-copy .as-meta {
  color: var(--muted-soft);
}

.as-profile-copy .as-meta span {
  margin: 0 5px;
}

.as-section {
  padding: 15px 0;
  border-top: 1px solid var(--line-soft);
}

.as-section:first-of-type {
  border-top: none;
  padding-top: 0;
}

.as-section-head {
  margin-bottom: 12px;
}

.as-section-head h3 {
  font-family: var(--font-display);
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
}

.as-inline {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
}

.as-inline :deep(.el-input) {
  flex: 1;
}

.as-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 14px;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
  background: var(--surface-soft);
}

.as-row-copy strong {
  font-size: 12.5px;
  color: var(--ink);
}

.as-row-copy p {
  margin-top: 3px;
  font-size: 11px;
  color: var(--muted);
}

.as-pref-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.as-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 11.5px;
  color: var(--muted);
}

.as-order {
  width: 100%;
}

.as-order :deep(.el-radio-button) {
  flex: 1;
}

.as-order :deep(.el-radio-button__inner) {
  width: 100%;
  border-color: var(--line);
  background: var(--surface);
  color: var(--ink-soft);
  box-shadow: none;
}

.as-order :deep(.el-radio-button__original-radio:checked + .el-radio-button__inner) {
  border-color: var(--btn-primary-bg);
  background: var(--btn-primary-bg);
  color: var(--btn-primary-ink);
  box-shadow: none;
}

.as-pref-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  margin-top: 12px;
}

.as-logout {
  float: left;
}

@media (max-width: 560px) {
  .as-pref-grid {
    grid-template-columns: 1fr;
  }

  .as-inline {
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
