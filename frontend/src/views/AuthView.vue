<template>
  <div class="auth-page">
    <div class="auth-card section-card">
      <div class="auth-head">
        <h1>校园活动平台</h1>
        <p>校园活动发现与个人日程管理</p>
      </div>

      <el-tabs v-model="activeTab" stretch>
        <el-tab-pane label="登录" name="login">
          <el-form
            ref="loginFormRef"
            :model="loginForm"
            :rules="loginRules"
            label-position="top"
            @submit.prevent="handleLogin"
          >
            <el-form-item label="用户名" prop="username" :error="fieldErrorMap.username">
              <el-input
                v-model="loginForm.username"
                placeholder="请输入用户名"
                autocomplete="username"
              />
            </el-form-item>

            <el-form-item label="密码" prop="password" :error="fieldErrorMap.password">
              <el-input
                v-model="loginForm.password"
                type="password"
                show-password
                placeholder="请输入密码"
                autocomplete="current-password"
              />
            </el-form-item>

            <el-alert
              v-if="formError"
              :title="formError"
              type="error"
              show-icon
              :closable="false"
              class="form-alert"
            />

            <el-button
              type="primary"
              native-type="submit"
              class="submit-btn"
              :loading="submitting"
            >
              登录
            </el-button>
          </el-form>
        </el-tab-pane>

        <el-tab-pane label="注册" name="register">
          <el-form
            ref="registerFormRef"
            :model="registerForm"
            :rules="registerRules"
            label-position="top"
            @submit.prevent="handleRegister"
          >
            <el-form-item label="用户名" prop="username" :error="fieldErrorMap.username">
              <el-input
                v-model="registerForm.username"
                placeholder="3～32 位字母、数字或下划线"
                autocomplete="username"
              />
            </el-form-item>

            <el-form-item label="昵称" prop="displayName" :error="fieldErrorMap.displayName">
              <el-input
                v-model="registerForm.displayName"
                placeholder="1～50 个字符"
                maxlength="50"
              />
            </el-form-item>

            <el-form-item label="密码" prop="password" :error="fieldErrorMap.password">
              <el-input
                v-model="registerForm.password"
                type="password"
                show-password
                placeholder="8～64 位字符"
                autocomplete="new-password"
              />
            </el-form-item>

            <el-alert
              v-if="formError"
              :title="formError"
              type="error"
              show-icon
              :closable="false"
              class="form-alert"
            />

            <el-button
              type="primary"
              native-type="submit"
              class="submit-btn"
              :loading="submitting"
            >
              注册账号
            </el-button>
          </el-form>
        </el-tab-pane>
      </el-tabs>

      <div class="demo-row">
        <span>测试账号：</span>
        <button type="button" class="demo-link" @click="fillDemo('demo_student_1', 'demo-only-1!')">
          学生一
        </button>
        <span class="sep">/</span>
        <button type="button" class="demo-link" @click="fillDemo('demo_student_2', 'demo-only-2!')">
          学生二
        </button>
        <span class="sep">/</span>
        <button type="button" class="demo-link" @click="fillDemo('demo_admin', 'demo-admin-1!')">
          管理员
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { loginAccount, registerAccount } from '../stores/auth.js';

const route = useRoute();
const router = useRouter();

const activeTab = ref('login');
const submitting = ref(false);
const formError = ref('');
const fieldErrorMap = reactive({});

const loginFormRef = ref();
const registerFormRef = ref();

const loginForm = reactive({
  username: '',
  password: '',
});

const registerForm = reactive({
  username: '',
  displayName: '',
  password: '',
});

const usernameValidator = (_rule, value, callback) => {
  const stripped = (value || '').trim();
  if (!/^[A-Za-z0-9_]{3,32}$/.test(stripped)) {
    callback(new Error('用户名须为 3～32 位英文字母、数字或下划线'));
    return;
  }
  callback();
};

const passwordValidator = (_rule, value, callback) => {
  const len = Array.from(value || '').length;
  if (len < 8 || len > 64) {
    callback(new Error('密码长度须为 8～64 个字符'));
    return;
  }
  callback();
};

const displayNameValidator = (_rule, value, callback) => {
  const stripped = (value || '').trim();
  const len = Array.from(stripped).length;
  if (len < 1 || len > 50) {
    callback(new Error('昵称须为 1～50 个字符'));
    return;
  }
  callback();
};

const loginRules = {
  username: [{ required: true, validator: usernameValidator, trigger: 'blur' }],
  password: [{ required: true, validator: passwordValidator, trigger: 'blur' }],
};

const registerRules = {
  username: [{ required: true, validator: usernameValidator, trigger: 'blur' }],
  displayName: [{ required: true, validator: displayNameValidator, trigger: 'blur' }],
  password: [{ required: true, validator: passwordValidator, trigger: 'blur' }],
};

watch(activeTab, () => {
  clearErrors();
});

function clearErrors() {
  formError.value = '';
  for (const key of Object.keys(fieldErrorMap)) {
    delete fieldErrorMap[key];
  }
}

function applyApiErrors(err) {
  clearErrors();
  formError.value = err.message || '操作失败';
  if (Array.isArray(err.fieldErrors)) {
    for (const fe of err.fieldErrors) {
      if (fe.field) {
        fieldErrorMap[fe.field] = fe.message;
      }
    }
  }
}

function fillDemo(username, password) {
  activeTab.value = 'login';
  clearErrors();
  loginForm.username = username;
  loginForm.password = password;
}

async function handleLogin() {
  clearErrors();
  const valid = await loginFormRef.value?.validate().catch(() => false);
  if (!valid) return;

  submitting.value = true;
  try {
    const profile = await loginAccount({
      username: loginForm.username,
      password: loginForm.password,
    });
    ElMessage.success(`欢迎回来，${profile.displayName}`);
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/';
    router.replace(redirect || '/');
  } catch (err) {
    applyApiErrors(err);
  } finally {
    submitting.value = false;
  }
}

async function handleRegister() {
  clearErrors();
  const valid = await registerFormRef.value?.validate().catch(() => false);
  if (!valid) return;

  submitting.value = true;
  try {
    const created = await registerAccount({
      username: registerForm.username,
      password: registerForm.password,
      displayName: registerForm.displayName,
    });
    ElMessage.success(`账号 ${created.username} 注册成功，请登录`);
    loginForm.username = created.username;
    loginForm.password = '';
    registerForm.password = '';
    activeTab.value = 'login';
  } catch (err) {
    applyApiErrors(err);
  } finally {
    submitting.value = false;
  }
}
</script>

<style scoped>
.auth-page {
  width: 100%;
  min-height: 100vh;
  padding: 24px 16px;
  background: var(--cap-bg);
  display: flex;
  align-items: center;
  justify-content: center;
}

.auth-card {
  width: 100%;
  max-width: 380px;
  padding: 28px 28px 22px;
}

.auth-head {
  text-align: center;
  margin-bottom: 18px;
}

.auth-head h1 {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: var(--cap-primary);
}

.auth-head p {
  margin: 6px 0 0;
  font-size: 13px;
  color: var(--cap-text-muted);
}

.form-alert {
  margin-bottom: 14px;
}

.submit-btn {
  width: 100%;
  margin-top: 4px;
}

.demo-row {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid #f0f2f5;
  text-align: center;
  font-size: 12px;
  color: var(--cap-text-muted);
}

.demo-link {
  border: none;
  background: none;
  padding: 0 2px;
  font-size: 12px;
  color: var(--cap-primary);
  cursor: pointer;
}

.demo-link:hover {
  text-decoration: underline;
}

.sep {
  margin: 0 4px;
  color: var(--cap-border-strong);
}
</style>
