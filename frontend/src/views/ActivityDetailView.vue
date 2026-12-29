<template>
  <div class="detail-view">
    <div class="breadcrumb">
      <router-link to="/">活动首页</router-link>
      <span class="sep">/</span>
      <span>{{ activity?.title || '活动详情' }}</span>
    </div>

    <div v-if="loading" class="section-card" style="padding: 24px">
      <el-skeleton :rows="7" animated />
    </div>

    <el-alert
      v-else-if="loadError"
      :title="loadError"
      type="error"
      show-icon
      :closable="false"
    />

    <template v-else-if="activity">
      <section class="summary-card section-card">
        <div class="cover-col">
          <img
            v-if="!imgError"
            :src="activity.imageUrl"
            :alt="activity.title"
            class="detail-cover"
            @error="imgError = true"
          />
          <div v-else class="detail-cover-fallback">{{ activity.category }}</div>
        </div>

        <div class="info-col">
          <div class="title-row">
            <h1 class="detail-title">{{ activity.title }}</h1>
            <el-tag size="small" :type="statusTagType">{{ statusLabel }}</el-tag>
            <el-tag v-if="activity.registered" size="small" type="success">已报名</el-tag>
          </div>

          <dl class="meta-list">
            <div class="meta-item">
              <dt>时间</dt>
              <dd>{{ formatShanghaiRange(activity.startAt, activity.endAt) }}</dd>
            </div>
            <div class="meta-item">
              <dt>地点</dt>
              <dd>{{ activity.location }}</dd>
            </div>
            <div class="meta-item">
              <dt>学院</dt>
              <dd>{{ activity.college }} · {{ activity.category }}</dd>
            </div>
            <div class="meta-item">
              <dt>主办方</dt>
              <dd>{{ activity.organizer }}</dd>
            </div>
            <div class="meta-item">
              <dt>截止时间</dt>
              <dd>{{ formatShanghaiDateTime(activity.registrationDeadline) }}</dd>
            </div>
            <div class="meta-item">
              <dt>报名人数</dt>
              <dd>
                当前 {{ activity.registrationCount }} 人
                <template v-if="activity.capacity !== null">
                  （剩余 {{ activity.remainingCapacity }} / {{ activity.capacity }}）
                </template>
                <template v-else>（不限名额）</template>
              </dd>
            </div>
          </dl>

          <el-alert
            v-if="!activity.registered && conflicts.length > 0"
            type="warning"
            show-icon
            :closable="false"
            class="inline-alert"
          >
            <template #title>
              与你已报名的「{{ conflicts[0].title }}」等 {{ conflicts.length }} 场活动时间重叠
            </template>
          </el-alert>

          <el-alert
            v-if="!activity.registered && !activity.registrationOpen"
            :title="
              activity.registrationClosedReason === 'REGISTRATION_FULL'
                ? '当前名额已满，暂不接受新增报名'
                : '已过报名截止时间，暂不接受新增报名'
            "
            type="info"
            show-icon
            :closable="false"
            class="inline-alert"
          />

          <div class="action-row">
            <el-button
              v-if="!activity.registered"
              type="primary"
              :disabled="!activity.registrationOpen"
              :loading="regLoading"
              @click="handleRegister(false)"
            >
              我要参加
            </el-button>
            <el-button
              v-else
              type="danger"
              plain
              :loading="regLoading"
              @click="handleCancelRegistration"
            >
              取消参加
            </el-button>

            <el-button
              :type="activity.favorited ? 'warning' : 'default'"
              plain
              :loading="favLoading"
              @click="handleToggleFavorite"
            >
              {{ activity.favorited ? '已收藏' : '收藏活动' }}
            </el-button>
          </div>
        </div>
      </section>

      <section class="desc-card section-card">
        <h2>活动详情</h2>
        <p class="desc-text">{{ activity.description }}</p>
      </section>
    </template>

    <ConflictDialog
      v-model:visible="conflictDialogVisible"
      :conflicts="pendingConflicts"
      :confirming="regLoading"
      @confirm="handleRegister(true)"
    />
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import ConflictDialog from '../components/ConflictDialog.vue';
import { activityApi } from '../api/endpoints.js';
import { bumpDataVersion } from '../stores/auth.js';
import { formatShanghaiDateTime, formatShanghaiRange } from '../utils/time.js';

const route = useRoute();

const loading = ref(true);
const loadError = ref('');
const activity = ref(null);
const conflicts = ref([]);
const imgError = ref(false);

const regLoading = ref(false);
const favLoading = ref(false);
const conflictDialogVisible = ref(false);
const pendingConflicts = ref([]);
let detailRequestId = 0;
let conflictRequestId = 0;

const statusLabel = computed(() => {
  switch (activity.value?.status) {
    case 'UPCOMING':
      return '即将开始';
    case 'ONGOING':
      return '进行中';
    case 'ENDED':
      return '已结束';
    default:
      return '';
  }
});

const statusTagType = computed(() => {
  switch (activity.value?.status) {
    case 'UPCOMING':
      return 'primary';
    case 'ONGOING':
      return 'success';
    default:
      return 'info';
  }
});

async function loadDetail() {
  const id = route.params.id;
  const requestId = ++detailRequestId;
  loading.value = true;
  loadError.value = '';
  imgError.value = false;
  try {
    const detail = await activityApi.detail(id);
    if (requestId !== detailRequestId || route.params.id !== id) return;
    activity.value = detail;

    activityApi.recordRecentView(id).catch(() => {});

    if (!detail.registered && detail.registrationOpen) {
      loadConflicts(id);
    } else {
      conflicts.value = [];
    }
  } catch (err) {
    if (requestId !== detailRequestId || route.params.id !== id) return;
    loadError.value = err.message || '加载活动详情失败';
  } finally {
    if (requestId === detailRequestId) loading.value = false;
  }
}

async function loadConflicts(id) {
  const requestId = ++conflictRequestId;
  try {
    const res = await activityApi.getConflicts(id);
    if (requestId !== conflictRequestId || route.params.id !== id) return;
    conflicts.value = res.conflicts || [];
  } catch {
    if (requestId !== conflictRequestId || route.params.id !== id) return;
    conflicts.value = [];
  }
}

function applyRegistrationResult(res) {
  if (!activity.value) return;
  activity.value.registered = res.registered;
  activity.value.registrationCount = res.registrationCount;
  activity.value.remainingCapacity = res.remainingCapacity;
  activity.value.registrationOpen = res.registrationOpen;
  activity.value.registrationClosedReason = res.registrationClosedReason;
}

async function handleRegister(allowConflict) {
  if (!activity.value || regLoading.value) return;
  regLoading.value = true;
  try {
    const res = await activityApi.register(activity.value.id, allowConflict);
    applyRegistrationResult(res);
    conflictDialogVisible.value = false;
    conflicts.value = [];
    bumpDataVersion();
    ElMessage.success('报名成功');
  } catch (err) {
    if (err.status === 409 && err.code === 'SCHEDULE_CONFLICT') {
      pendingConflicts.value = err.details?.conflicts || [];
      conflictDialogVisible.value = true;
    } else {
      ElMessage.error(err.message || '报名失败');
      loadDetail();
    }
  } finally {
    regLoading.value = false;
  }
}

async function handleCancelRegistration() {
  if (!activity.value || regLoading.value) return;
  try {
    await ElMessageBox.confirm('确认取消报名该活动吗？', '取消报名', {
      confirmButtonText: '确认取消',
      cancelButtonText: '返回',
      type: 'warning',
    });
  } catch {
    return;
  }

  regLoading.value = true;
  try {
    const res = await activityApi.cancelRegistration(activity.value.id);
    applyRegistrationResult(res);
    bumpDataVersion();
    ElMessage.success('已取消报名');
    if (activity.value.registrationOpen) {
      loadConflicts(activity.value.id);
    }
  } catch (err) {
    ElMessage.error(err.message || '取消报名失败');
  } finally {
    regLoading.value = false;
  }
}

async function handleToggleFavorite() {
  if (!activity.value || favLoading.value) return;
  favLoading.value = true;
  try {
    const res = activity.value.favorited
      ? await activityApi.unfavorite(activity.value.id)
      : await activityApi.favorite(activity.value.id);
    activity.value.favorited = res.favorited;
    bumpDataVersion();
    ElMessage.success(res.favorited ? '已收藏' : '已取消收藏');
  } catch (err) {
    ElMessage.error(err.message || '收藏操作失败');
  } finally {
    favLoading.value = false;
  }
}

watch(
  () => route.params.id,
  () => {
    loadDetail();
  }
);

onMounted(() => {
  loadDetail();
});
</script>

<style scoped>
.breadcrumb {
  font-size: 13px;
  color: var(--cap-text-muted);
  margin-bottom: 14px;
}

.breadcrumb a {
  color: var(--cap-primary);
}

.breadcrumb a:hover {
  text-decoration: underline;
}

.sep {
  margin: 0 6px;
}

.summary-card {
  padding: 20px;
  display: grid;
  grid-template-columns: 380px 1fr;
  gap: 24px;
  align-items: start;
  margin-bottom: 16px;
}

.cover-col {
  aspect-ratio: 16 / 9;
  border-radius: 4px;
  overflow: hidden;
  background: #ece8df;
}

.detail-cover {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.detail-cover-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  font-weight: 600;
  color: var(--cap-text-secondary);
}

.title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
}

.detail-title {
  margin: 0;
  font-size: 22px;
  font-weight: 600;
  color: var(--cap-text);
}

.meta-list {
  margin: 0 0 16px;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.meta-item {
  display: flex;
  font-size: 14px;
  line-height: 1.5;
}

.meta-item dt {
  width: 76px;
  flex-shrink: 0;
  color: var(--cap-text-muted);
}

.meta-item dd {
  margin: 0;
  color: var(--cap-text);
}

.inline-alert {
  margin-bottom: 12px;
}

.action-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.desc-card {
  padding: 20px 24px;
}

.desc-card h2 {
  margin: 0 0 12px;
  font-size: 16px;
  font-weight: 600;
  color: var(--cap-text);
}

.desc-text {
  margin: 0;
  font-size: 14px;
  line-height: 1.8;
  color: var(--cap-text-secondary);
  white-space: pre-wrap;
}

@media (max-width: 860px) {
  .summary-card {
    grid-template-columns: 1fr;
    gap: 16px;
  }
}
</style>
