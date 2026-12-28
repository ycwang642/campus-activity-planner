<template>
  <div class="profile-view">
    <div class="profile-card section-card">
      <div class="profile-head">
        <div>
          <h1 class="page-title">个人资料</h1>
          <p class="account-meta">
            账号：<strong>{{ profile?.username || '—' }}</strong>
            <span class="dot">·</span>
            身份：{{ profile?.role === 'ADMIN' ? '管理员' : '学生' }}
          </p>
        </div>
        <el-button
          v-if="profile?.role === 'ADMIN'"
          size="small"
          plain
          @click="router.push('/admin')"
        >
          进入活动管理
        </el-button>
      </div>

      <el-form
        ref="formRef"
        v-loading="loading"
        :model="form"
        :rules="rules"
        label-position="top"
        @submit.prevent="handleSave"
      >
        <el-form-item label="昵称" prop="displayName" :error="fieldErrorMap.displayName">
          <el-input
            v-model="form.displayName"
            maxlength="50"
            show-word-limit
            placeholder="1～50 个字符"
          />
        </el-form-item>

        <el-form-item label="个人简介" prop="bio" :error="fieldErrorMap.bio">
          <el-input
            v-model="form.bio"
            type="textarea"
            :rows="4"
            maxlength="200"
            show-word-limit
            placeholder="选填，最多 200 字"
          />
        </el-form-item>

        <el-alert
          v-if="formError"
          :title="formError"
          type="error"
          show-icon
          :closable="false"
          style="margin-bottom: 14px"
        />

        <div class="form-footer">
          <el-button type="primary" native-type="submit" :loading="saving">
            保存资料
          </el-button>
          <el-button @click="resetForm">还原</el-button>
        </div>
      </el-form>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { authApi } from '../api/endpoints.js';
import { authStore, updateStoredProfile } from '../stores/auth.js';

const router = useRouter();
const formRef = ref();
const loading = ref(false);
const saving = ref(false);
const formError = ref('');
const fieldErrorMap = reactive({});

const profile = ref(authStore.user);
const form = reactive({
  displayName: authStore.user?.displayName || '',
  bio: authStore.user?.bio || '',
});

const rules = {
  displayName: [
    {
      required: true,
      validator: (_rule, value, callback) => {
        const len = Array.from((value || '').trim()).length;
        if (len < 1 || len > 50) {
          callback(new Error('昵称须为 1～50 个字符'));
          return;
        }
        callback();
      },
      trigger: 'blur',
    },
  ],
  bio: [
    {
      validator: (_rule, value, callback) => {
        const len = Array.from((value || '').trim()).length;
        if (len > 200) {
          callback(new Error('个人简介不能超过 200 个字符'));
          return;
        }
        callback();
      },
      trigger: 'blur',
    },
  ],
};

function syncForm(data) {
  profile.value = data;
  form.displayName = data?.displayName || '';
  form.bio = data?.bio || '';
}

function resetForm() {
  formError.value = '';
  for (const k of Object.keys(fieldErrorMap)) delete fieldErrorMap[k];
  syncForm(profile.value);
}

async function loadProfile() {
  loading.value = true;
  try {
    const data = await authApi.getProfile();
    updateStoredProfile(data);
    syncForm(data);
  } catch (err) {
    ElMessage.error(err.message || '读取个人资料失败');
  } finally {
    loading.value = false;
  }
}

async function handleSave() {
  formError.value = '';
  for (const k of Object.keys(fieldErrorMap)) delete fieldErrorMap[k];

  const valid = await formRef.value?.validate().catch(() => false);
  if (!valid) return;

  saving.value = true;
  try {
    const updated = await authApi.updateProfile({
      displayName: form.displayName.trim(),
      bio: form.bio,
    });
    updateStoredProfile(updated);
    syncForm(updated);
    ElMessage.success('个人资料已保存');
  } catch (err) {
    formError.value = err.message || '保存失败';
    if (Array.isArray(err.fieldErrors)) {
      for (const fe of err.fieldErrors) {
        if (fe.field) fieldErrorMap[fe.field] = fe.message;
      }
    }
  } finally {
    saving.value = false;
  }
}

onMounted(() => {
  loadProfile();
});
</script>

<style scoped>
.profile-card {
  max-width: 620px;
  margin: 0 auto;
  padding: 24px 26px;
}

.profile-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 16px;
  margin-bottom: 18px;
  border-bottom: 1px solid #f0f2f5;
}

.account-meta {
  margin: 6px 0 0;
  font-size: 13px;
  color: var(--cap-text-secondary);
}

.dot {
  margin: 0 6px;
  color: var(--cap-border-strong);
}

.form-footer {
  display: flex;
  gap: 10px;
}
</style>
