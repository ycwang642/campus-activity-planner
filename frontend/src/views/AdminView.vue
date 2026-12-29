<template>
  <div class="admin-view">
    <div class="page-header">
      <h1 class="page-title">活动管理</h1>
      <el-button type="primary" @click="openCreateDialog">新建活动</el-button>
    </div>

    <el-tabs v-model="activeTab">
      <el-tab-pane label="活动列表" name="activities">
        <div class="section-card admin-filter">
          <el-input
            v-model="filters.keyword"
            placeholder="搜索活动名称"
            clearable
            style="width: 210px"
            @keyup.enter="fetchActivities"
          />
          <el-input
            v-model="filters.college"
            placeholder="学院完整名称"
            clearable
            style="width: 170px"
            @keyup.enter="fetchActivities"
          />
          <el-input
            v-model="filters.category"
            placeholder="活动类别"
            clearable
            style="width: 130px"
            @keyup.enter="fetchActivities"
          />
          <el-select
            v-model="filters.publicationStatus"
            placeholder="发布状态"
            clearable
            style="width: 130px"
            @change="fetchActivities"
          >
            <el-option label="草稿" value="DRAFT" />
            <el-option label="已发布" value="PUBLISHED" />
            <el-option label="已下架" value="UNPUBLISHED" />
          </el-select>
          <el-button type="primary" @click="fetchActivities">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>

        <div class="section-card admin-table-wrap">
          <el-table v-loading="loading" :data="activities" stripe style="width: 100%">
            <el-table-column prop="id" label="ID" width="68" />
            <el-table-column prop="title" label="活动名称" min-width="180" show-overflow-tooltip />
            <el-table-column prop="college" label="学院" width="130" show-overflow-tooltip />
            <el-table-column prop="category" label="类别" width="80" />
            <el-table-column label="活动时间" min-width="200">
              <template #default="{ row }">
                {{ formatShanghaiRange(row.startAt, row.endAt) }}
              </template>
            </el-table-column>
            <el-table-column label="报名" width="95">
              <template #default="{ row }">
                {{ row.registrationCount }} / {{ row.capacity ?? '不限' }}
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="pubTagType(row.publicationStatus)" size="small">
                  {{ pubLabel(row.publicationStatus) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" fixed="right" min-width="240">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openEditDialog(row)">
                  编辑
                </el-button>
                <el-button
                  v-if="row.publicationStatus !== 'PUBLISHED'"
                  link
                  type="success"
                  size="small"
                  @click="changeStatus(row, 'PUBLISHED')"
                >
                  发布
                </el-button>
                <el-button
                  v-if="row.publicationStatus === 'PUBLISHED'"
                  link
                  type="warning"
                  size="small"
                  @click="changeStatus(row, 'UNPUBLISHED')"
                >
                  下架
                </el-button>
                <el-button
                  v-if="row.publicationStatus !== 'DRAFT'"
                  link
                  type="info"
                  size="small"
                  @click="changeStatus(row, 'DRAFT')"
                >
                  转为草稿
                </el-button>
                <el-button link type="primary" size="small" @click="openRosterDialog(row)">
                  报名名单
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </el-tab-pane>

      <el-tab-pane label="报名统计" name="statistics">
        <div class="section-card summary-strip">
          <span>活动总数：<strong>{{ stats.activityTotal }}</strong></span>
          <span class="sep">|</span>
          <span>当前有效报名总数：<strong>{{ stats.registrationTotal }}</strong></span>
          <span class="sep">|</span>
          <span>涉及学院：<strong>{{ stats.byCollege.length }}</strong></span>
          <span class="sep">|</span>
          <span>活动类别：<strong>{{ stats.byCategory.length }}</strong></span>
        </div>

        <div class="stats-tables">
          <div class="section-card stats-panel">
            <h3>按学院统计</h3>
            <el-table :data="stats.byCollege" size="small" stripe>
              <el-table-column prop="college" label="学院" min-width="150" />
              <el-table-column prop="activityCount" label="活动数" width="85" align="right" />
              <el-table-column prop="registrationCount" label="报名人次" width="95" align="right" />
            </el-table>
          </div>

          <div class="section-card stats-panel">
            <h3>按类别统计</h3>
            <el-table :data="stats.byCategory" size="small" stripe>
              <el-table-column prop="category" label="类别" min-width="130" />
              <el-table-column prop="activityCount" label="活动数" width="85" align="right" />
              <el-table-column prop="registrationCount" label="报名人次" width="95" align="right" />
            </el-table>
          </div>
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog
      v-model="editorVisible"
      :title="editingId ? `编辑活动 #${editingId}` : '新建活动（保存为草稿）'"
      width="620px"
      destroy-on-close
    >
      <el-form ref="editorFormRef" :model="editorForm" :rules="editorRules" label-position="top">
        <div class="form-grid-2">
          <el-form-item label="活动名称" prop="title" :error="fieldErrors.title">
            <el-input v-model="editorForm.title" maxlength="100" />
          </el-form-item>
          <el-form-item label="主办方" prop="organizer" :error="fieldErrors.organizer">
            <el-input v-model="editorForm.organizer" maxlength="100" />
          </el-form-item>
          <el-form-item label="所属学院" prop="college" :error="fieldErrors.college">
            <el-input v-model="editorForm.college" maxlength="100" placeholder="如：软件工程学院" />
          </el-form-item>
          <el-form-item label="活动类别" prop="category" :error="fieldErrors.category">
            <el-input v-model="editorForm.category" maxlength="32" placeholder="如：讲座" />
          </el-form-item>
          <el-form-item label="活动地点" prop="location" :error="fieldErrors.location">
            <el-input v-model="editorForm.location" maxlength="100" />
          </el-form-item>
          <el-form-item label="人数上限（留空不限）" prop="capacity" :error="fieldErrors.capacity">
            <el-input
              v-model="editorForm.capacity"
              type="number"
              min="1"
              placeholder="留空表示不限名额"
            />
          </el-form-item>
        </div>

        <el-form-item label="封面图片地址" prop="imageUrl" :error="fieldErrors.imageUrl">
          <el-input
            v-model="editorForm.imageUrl"
            placeholder="/images/photography-talk.jpg 或 https://..."
          />
        </el-form-item>

        <div class="form-grid-3">
          <el-form-item label="开始时间" prop="startAt" :error="fieldErrors.startAt">
            <el-date-picker
              v-model="editorForm.startAt"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              placeholder="选择开始时间"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="结束时间" prop="endAt" :error="fieldErrors.endAt">
            <el-date-picker
              v-model="editorForm.endAt"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              placeholder="选择结束时间"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item
            label="报名截止（可选）"
            prop="registrationDeadline"
            :error="fieldErrors.registrationDeadline"
          >
            <el-date-picker
              v-model="editorForm.registrationDeadline"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              clearable
              placeholder="默认同开始时间"
              style="width: 100%"
            />
          </el-form-item>
        </div>

        <el-form-item label="活动简介" prop="description" :error="fieldErrors.description">
          <el-input v-model="editorForm.description" type="textarea" :rows="4" />
        </el-form-item>

        <el-alert
          v-if="editorError"
          :title="editorError"
          type="error"
          show-icon
          :closable="false"
        />
      </el-form>

      <template #footer>
        <el-button @click="editorVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSaveActivity">
          {{ editingId ? '保存修改' : '创建草稿' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="rosterVisible" :title="`报名名单 · ${rosterTitle}`" width="580px">
      <div style="margin-bottom: 12px; font-size: 13px; color: var(--cap-text-secondary)">
        当前有效报名人数：<strong>{{ rosterCount }}</strong>
      </div>
      <el-table v-loading="rosterLoading" :data="rosterItems" stripe max-height="360">
        <el-table-column prop="userId" label="用户 ID" width="85" />
        <el-table-column prop="username" label="账号" width="145" />
        <el-table-column prop="displayName" label="昵称" min-width="120" />
        <el-table-column label="报名时间" width="160">
          <template #default="{ row }">
            {{ formatShanghaiDateTime(row.registeredAt) }}
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { adminApi } from '../api/endpoints.js';
import { bumpDataVersion } from '../stores/auth.js';
import {
  formatShanghaiDateTime,
  formatShanghaiLocalDateTime,
  formatShanghaiRange,
  toUtcSecondsIso,
} from '../utils/time.js';

const activeTab = ref('activities');
const loading = ref(false);
const activities = ref([]);

const stats = reactive({
  activityTotal: 0,
  registrationTotal: 0,
  byCollege: [],
  byCategory: [],
});

const filters = reactive({
  keyword: '',
  college: '',
  category: '',
  publicationStatus: '',
});

const editorVisible = ref(false);
const editingId = ref(null);
const saving = ref(false);
const editorError = ref('');
const editorFormRef = ref();
const fieldErrors = reactive({});

const editorForm = reactive({
  title: '',
  college: '',
  category: '',
  imageUrl: '/images/photography-talk.jpg',
  startAt: '',
  endAt: '',
  location: '',
  description: '',
  organizer: '',
  registrationDeadline: null,
  capacity: '',
});

function textRule(label, maxLength) {
  return {
    validator: (_rule, value, callback) => {
      const text = String(value || '').trim();
      const length = Array.from(text).length;
      if (length < 1 || length > maxLength) {
        callback(new Error(`${label}须为 1～${maxLength} 个字符`));
        return;
      }
      callback();
    },
    trigger: 'blur',
  };
}

function validImageUrl(value) {
  const text = String(value || '');
  if (text.length < 1 || text.length > 255 || /[^\x21-\x7e]/.test(text) || text.includes('\\')) {
    return false;
  }
  if (text.startsWith('/') && !text.startsWith('//')) return true;
  try {
    const url = new URL(text);
    return (url.protocol === 'http:' || url.protocol === 'https:') && Boolean(url.hostname);
  } catch {
    return false;
  }
}

function imageUrlRule() {
  return {
    validator: (_rule, value, callback) => {
      if (!validImageUrl(value)) {
        callback(new Error('图片地址须为站点根相对路径或有效的 HTTP(S) 地址，长度不超过 255 个字符'));
        return;
      }
      callback();
    },
    trigger: 'blur',
  };
}

function capacityRule() {
  return {
    validator: (_rule, value, callback) => {
      const text = String(value ?? '').trim();
      if (text === '') {
        callback();
        return;
      }
      const number = Number(text);
      if (!Number.isInteger(number) || number < 1 || number > 4_294_967_295) {
        callback(new Error('名额上限须为 1～4294967295 的整数，或留空表示不限'));
        return;
      }
      callback();
    },
    trigger: 'blur',
  };
}

const rosterVisible = ref(false);
const rosterLoading = ref(false);
const rosterTitle = ref('');
const rosterCount = ref(0);
const rosterItems = ref([]);
let statsRequestId = 0;
let activitiesRequestId = 0;
let rosterRequestId = 0;

const editorRules = {
  title: [textRule('活动名称', 100)],
  college: [textRule('所属学院', 100)],
  category: [textRule('活动类别', 32)],
  location: [textRule('活动地点', 100)],
  organizer: [textRule('主办方名称', 100)],
  imageUrl: [imageUrlRule()],
  capacity: [capacityRule()],
  startAt: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  endAt: [{ required: true, message: '请选择结束时间', trigger: 'change' }],
  description: [
    {
      validator: (_rule, value, callback) => {
        if (new TextEncoder().encode(value || '').length > 65535) {
          callback(new Error('活动简介的 UTF-8 编码不能超过 65535 字节'));
          return;
        }
        callback();
      },
      trigger: 'blur',
    },
  ],
};

function pubLabel(status) {
  switch (status) {
    case 'DRAFT':
      return '草稿';
    case 'PUBLISHED':
      return '已发布';
    case 'UNPUBLISHED':
      return '已下架';
    default:
      return status;
  }
}

function pubTagType(status) {
  switch (status) {
    case 'PUBLISHED':
      return 'success';
    case 'DRAFT':
      return 'info';
    default:
      return 'warning';
  }
}

async function fetchStats() {
  const requestId = ++statsRequestId;
  try {
    const res = await adminApi.getStatistics();
    if (requestId !== statsRequestId) return;
    stats.activityTotal = res.activityTotal || 0;
    stats.registrationTotal = res.registrationTotal || 0;
    stats.byCollege = res.byCollege || [];
    stats.byCategory = res.byCategory || [];
  } catch (err) {
    if (requestId !== statsRequestId) return;
    ElMessage.error(err.message || '加载统计数据失败');
  }
}

async function fetchActivities() {
  const requestId = ++activitiesRequestId;
  loading.value = true;
  try {
    const res = await adminApi.listActivities(filters);
    if (requestId !== activitiesRequestId) return;
    activities.value = res.items || [];
  } catch (err) {
    if (requestId !== activitiesRequestId) return;
    ElMessage.error(err.message || '加载活动列表失败');
  } finally {
    if (requestId === activitiesRequestId) loading.value = false;
  }
}

function resetFilters() {
  filters.keyword = '';
  filters.college = '';
  filters.category = '';
  filters.publicationStatus = '';
  fetchActivities();
}

function clearEditorErrors() {
  editorError.value = '';
  for (const k of Object.keys(fieldErrors)) delete fieldErrors[k];
}

function openCreateDialog() {
  editingId.value = null;
  clearEditorErrors();
  const tomorrow = new Date(Date.now() + 24 * 3600 * 1000);
  const end = new Date(tomorrow.getTime() + 2 * 3600 * 1000);

  Object.assign(editorForm, {
    title: '',
    college: '',
    category: '',
    imageUrl: '/images/photography-talk.jpg',
    startAt: formatShanghaiLocalDateTime(tomorrow.toISOString()),
    endAt: formatShanghaiLocalDateTime(end.toISOString()),
    location: '',
    description: '',
    organizer: '',
    registrationDeadline: null,
    capacity: '',
  });
  editorVisible.value = true;
}

function openEditDialog(row) {
  editingId.value = row.id;
  clearEditorErrors();
  Object.assign(editorForm, {
    title: row.title,
    college: row.college,
    category: row.category,
    imageUrl: row.imageUrl,
    startAt: formatShanghaiLocalDateTime(row.startAt),
    endAt: formatShanghaiLocalDateTime(row.endAt),
    location: row.location,
    description: row.description,
    organizer: row.organizer,
    registrationDeadline: row.registrationDeadline
      ? formatShanghaiLocalDateTime(row.registrationDeadline)
      : null,
    capacity: row.capacity !== null ? String(row.capacity) : '',
  });
  editorVisible.value = true;
}

async function handleSaveActivity() {
  clearEditorErrors();
  const valid = await editorFormRef.value?.validate().catch(() => false);
  if (!valid) return;

  const startIso = toUtcSecondsIso(editorForm.startAt);
  const endIso = toUtcSecondsIso(editorForm.endAt);
  const deadlineIso = editorForm.registrationDeadline
    ? toUtcSecondsIso(editorForm.registrationDeadline)
    : null;

  if (new Date(endIso) <= new Date(startIso)) {
    editorError.value = '结束时间必须晚于开始时间';
    return;
  }
  if (deadlineIso && new Date(deadlineIso) > new Date(startIso)) {
    editorError.value = '报名截止时间不能晚于活动开始时间';
    return;
  }

  let capacityVal = null;
  if (String(editorForm.capacity).trim() !== '') {
    const parsed = Number(editorForm.capacity);
    if (!Number.isInteger(parsed) || parsed < 1 || parsed > 4_294_967_295) {
      editorError.value = '名额上限须为 1～4294967295 的整数，或留空表示不限';
      return;
    }
    capacityVal = parsed;
  }

  const payload = {
    title: editorForm.title.trim(),
    college: editorForm.college.trim(),
    category: editorForm.category.trim(),
    imageUrl: editorForm.imageUrl.trim(),
    startAt: startIso,
    endAt: endIso,
    location: editorForm.location.trim(),
    description: editorForm.description,
    organizer: editorForm.organizer.trim(),
    registrationDeadline: deadlineIso,
    capacity: capacityVal,
  };

  saving.value = true;
  try {
    if (editingId.value) {
      await adminApi.updateActivity(editingId.value, payload);
      ElMessage.success('活动已更新');
    } else {
      await adminApi.createActivity(payload);
      ElMessage.success('活动草稿已创建');
    }
    editorVisible.value = false;
    bumpDataVersion();
    await Promise.all([fetchActivities(), fetchStats()]);
  } catch (err) {
    editorError.value = err.message || '保存活动失败';
    if (Array.isArray(err.fieldErrors)) {
      for (const fe of err.fieldErrors) {
        if (fe.field) fieldErrors[fe.field] = fe.message;
      }
    }
  } finally {
    saving.value = false;
  }
}

async function changeStatus(row, status) {
  try {
    await adminApi.updatePublicationStatus(row.id, status);
    ElMessage.success(`状态已切换为「${pubLabel(status)}」`);
    bumpDataVersion();
    await Promise.all([fetchActivities(), fetchStats()]);
  } catch (err) {
    ElMessage.error(err.message || '切换发布状态失败');
  }
}

async function openRosterDialog(row) {
  const requestId = ++rosterRequestId;
  rosterTitle.value = row.title;
  rosterItems.value = [];
  rosterCount.value = 0;
  rosterVisible.value = true;
  rosterLoading.value = true;
  try {
    const res = await adminApi.listRegistrations(row.id);
    if (requestId !== rosterRequestId) return;
    rosterCount.value = res.registrationCount || 0;
    rosterItems.value = res.items || [];
  } catch (err) {
    if (requestId !== rosterRequestId) return;
    ElMessage.error(err.message || '加载报名名单失败');
  } finally {
    if (requestId === rosterRequestId) rosterLoading.value = false;
  }
}

onMounted(() => {
  fetchStats();
  fetchActivities();
});
</script>

<style scoped>
.admin-filter {
  padding: 12px 16px;
  margin-bottom: 14px;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}

.admin-table-wrap {
  padding: 12px;
}

.summary-strip {
  padding: 14px 18px;
  margin-bottom: 14px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px;
  font-size: 14px;
  color: var(--cap-text-secondary);
}

.summary-strip strong {
  color: var(--cap-primary);
  font-size: 16px;
}

.sep {
  color: var(--cap-border);
}

.stats-tables {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.stats-panel {
  padding: 16px 18px;
}

.stats-panel h3 {
  margin: 0 0 12px;
  font-size: 15px;
  font-weight: 600;
}

.form-grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 14px;
}

.form-grid-3 {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 0 12px;
}

@media (max-width: 900px) {
  .stats-tables,
  .form-grid-2,
  .form-grid-3 {
    grid-template-columns: 1fr;
  }
}
</style>
