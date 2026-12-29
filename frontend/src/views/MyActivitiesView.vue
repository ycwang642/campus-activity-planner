<template>
  <div class="my-activities-view">
    <div class="page-header">
      <h1 class="page-title">我的活动</h1>
      <el-button plain size="small" @click="router.push('/')">返回活动首页</el-button>
    </div>

    <el-tabs v-model="activeTab">
      <el-tab-pane label="已报名" name="enrolled">
        <div class="tab-toolbar section-card">
          <el-radio-group v-model="enrolledStatus" size="small" @change="fetchEnrolled">
            <el-radio-button value="">全部</el-radio-button>
            <el-radio-button value="UPCOMING">即将开始</el-radio-button>
            <el-radio-button value="ONGOING">进行中</el-radio-button>
            <el-radio-button value="ENDED">已结束</el-radio-button>
          </el-radio-group>
          <span class="count-hint">共 {{ enrolledList.length }} 场</span>
        </div>

        <div v-if="enrolledLoading" class="section-card" style="padding: 20px">
          <el-skeleton :rows="4" animated />
        </div>

        <div v-else-if="enrolledList.length === 0" class="section-card empty-box">
          <el-empty description="暂无已报名活动">
            <el-button type="primary" @click="router.push('/')">去看看近期活动</el-button>
          </el-empty>
        </div>

        <div v-else class="enrolled-list section-card">
          <article v-for="item in enrolledList" :key="item.id" class="enrolled-row">
            <div class="date-block">
              <div class="date-day">{{ formatMonthDay(item.startAt) }}</div>
              <div class="date-time">
                {{ formatShanghaiTime(item.startAt) }} - {{ formatShanghaiTime(item.endAt) }}
              </div>
            </div>

            <div
              class="enrolled-info"
              :class="{ 'is-hidden': !isPublished(item) }"
              @click="openActivity(item)"
            >
              <div class="enrolled-title-row">
                <h3 class="enrolled-title">{{ item.title }}</h3>
                <el-tag size="small" :type="statusTagType(item.status)">
                  {{ statusLabel(item.status) }}
                </el-tag>
                <el-tag v-if="!isPublished(item)" size="small" type="warning">
                  {{ publicationLabel(item.publicationStatus) }}
                </el-tag>
              </div>
              <div class="enrolled-meta">
                {{ item.college }} · {{ item.category }} · {{ item.location }}
              </div>
            </div>

            <div class="enrolled-actions">
              <el-button v-if="isPublished(item)" size="small" @click="openActivity(item)">
                详情
              </el-button>
              <span v-else class="hidden-detail">{{ publicationLabel(item.publicationStatus) }}</span>
              <el-button
                size="small"
                type="danger"
                plain
                :loading="cancelingId === item.id"
                @click="handleCancel(item)"
              >
                取消报名
              </el-button>
            </div>
          </article>
        </div>
      </el-tab-pane>

      <el-tab-pane label="日程月历" name="calendar">
        <CalendarGrid
          :year="calendarYear"
          :month="calendarMonth"
          :activities="calendarList"
          :loading="calendarLoading"
          @change-month="handleMonthChange"
        />
      </el-tab-pane>

      <el-tab-pane label="我的收藏" name="favorites">
        <div v-if="favoritesLoading" class="section-card" style="padding: 20px">
          <el-skeleton :rows="4" animated />
        </div>
        <div v-else-if="favoritesList.length === 0" class="section-card empty-box">
          <el-empty description="暂无收藏的活动">
            <el-button @click="router.push('/')">前往活动首页</el-button>
          </el-empty>
        </div>
        <div v-else class="activity-grid">
          <ActivityCard
            v-for="item in favoritesList"
            :key="item.id"
            :activity="item"
            :fav-loading="favLoadingId === item.id"
            @toggle-favorite="handleToggleFavorite"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="浏览记录" name="recent">
        <div v-if="recentLoading" class="section-card" style="padding: 20px">
          <el-skeleton :rows="4" animated />
        </div>
        <div v-else-if="recentList.length === 0" class="section-card empty-box">
          <el-empty description="暂无最近浏览记录">
            <el-button @click="router.push('/')">前往活动首页</el-button>
          </el-empty>
        </div>
        <div v-else class="activity-grid">
          <ActivityCard
            v-for="item in recentList"
            :key="item.id"
            :activity="item"
            :fav-loading="favLoadingId === item.id"
            @toggle-favorite="handleToggleFavorite"
          />
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import ActivityCard from '../components/ActivityCard.vue';
import CalendarGrid from '../components/CalendarGrid.vue';
import { activityApi } from '../api/endpoints.js';
import { authStore, bumpDataVersion } from '../stores/auth.js';
import {
  formatShanghaiTime,
  getMonthRange,
  getShanghaiDateKey,
  getShanghaiTodayParts,
} from '../utils/time.js';

const router = useRouter();
const today = getShanghaiTodayParts();

const activeTab = ref('enrolled');

const enrolledStatus = ref('');
const enrolledList = ref([]);
const enrolledLoading = ref(false);
const cancelingId = ref(null);

const calendarYear = ref(today.year);
const calendarMonth = ref(today.month);
const calendarList = ref([]);
const calendarLoading = ref(false);

const favoritesList = ref([]);
const favoritesLoading = ref(false);

const recentList = ref([]);
const recentLoading = ref(false);

const favLoadingId = ref(null);
let enrolledRequestId = 0;
let calendarRequestId = 0;
let favoritesRequestId = 0;
let recentRequestId = 0;

function formatMonthDay(isoUtc) {
  const key = getShanghaiDateKey(isoUtc);
  if (!key) return '—';
  const [, m, d] = key.split('-');
  return `${Number(m)}月${Number(d)}日`;
}

function statusLabel(status) {
  switch (status) {
    case 'UPCOMING':
      return '即将开始';
    case 'ONGOING':
      return '进行中';
    case 'ENDED':
      return '已结束';
    default:
      return status || '';
  }
}

function statusTagType(status) {
  switch (status) {
    case 'UPCOMING':
      return 'primary';
    case 'ONGOING':
      return 'success';
    default:
      return 'info';
  }
}

function isPublished(activity) {
  return activity.publicationStatus === 'PUBLISHED';
}

function publicationLabel(status) {
  return status === 'DRAFT' ? '暂未发布' : '已下架';
}

function openActivity(activity) {
  if (isPublished(activity)) {
    router.push(`/activities/${activity.id}`);
  }
}

async function fetchEnrolled() {
  const requestId = ++enrolledRequestId;
  enrolledLoading.value = true;
  try {
    const res = await activityApi.listMyActivities({
      status: enrolledStatus.value || undefined,
    });
    if (requestId !== enrolledRequestId) return;
    enrolledList.value = res.items || [];
  } catch (err) {
    if (requestId !== enrolledRequestId) return;
    ElMessage.error(err.message || '加载已报名活动失败');
  } finally {
    if (requestId === enrolledRequestId) enrolledLoading.value = false;
  }
}

async function fetchCalendar() {
  const requestId = ++calendarRequestId;
  calendarLoading.value = true;
  try {
    const { from, to } = getMonthRange(calendarYear.value, calendarMonth.value);
    const res = await activityApi.listMyActivities({ from, to });
    if (requestId !== calendarRequestId) return;
    calendarList.value = res.items || [];
  } catch (err) {
    if (requestId !== calendarRequestId) return;
    ElMessage.error(err.message || '加载活动日历失败');
  } finally {
    if (requestId === calendarRequestId) calendarLoading.value = false;
  }
}

async function fetchFavorites() {
  const requestId = ++favoritesRequestId;
  favoritesLoading.value = true;
  try {
    const res = await activityApi.listFavorites();
    if (requestId !== favoritesRequestId) return;
    favoritesList.value = res.items || [];
  } catch (err) {
    if (requestId !== favoritesRequestId) return;
    ElMessage.error(err.message || '加载收藏列表失败');
  } finally {
    if (requestId === favoritesRequestId) favoritesLoading.value = false;
  }
}

async function fetchRecent() {
  const requestId = ++recentRequestId;
  recentLoading.value = true;
  try {
    const res = await activityApi.listRecent();
    if (requestId !== recentRequestId) return;
    recentList.value = res.items || [];
  } catch (err) {
    if (requestId !== recentRequestId) return;
    ElMessage.error(err.message || '加载浏览记录失败');
  } finally {
    if (requestId === recentRequestId) recentLoading.value = false;
  }
}

function handleMonthChange({ year, month }) {
  calendarYear.value = year;
  calendarMonth.value = month;
  fetchCalendar();
}

async function handleCancel(item) {
  try {
    await ElMessageBox.confirm(`确认取消报名「${item.title}」吗？`, '取消报名', {
      confirmButtonText: '确认取消',
      cancelButtonText: '返回',
      type: 'warning',
    });
  } catch {
    return;
  }

  cancelingId.value = item.id;
  try {
    await activityApi.cancelRegistration(item.id);
    bumpDataVersion();
    ElMessage.success('已取消报名');
    await Promise.all([fetchEnrolled(), fetchCalendar()]);
  } catch (err) {
    ElMessage.error(err.message || '取消报名失败');
  } finally {
    cancelingId.value = null;
  }
}

async function handleToggleFavorite(activity) {
  if (favLoadingId.value === activity.id) return;
  favLoadingId.value = activity.id;
  try {
    const res = activity.favorited
      ? await activityApi.unfavorite(activity.id)
      : await activityApi.favorite(activity.id);
    activity.favorited = res.favorited;
    bumpDataVersion();
    ElMessage.success(res.favorited ? '已收藏' : '已取消收藏');
    fetchFavorites();
  } catch (err) {
    ElMessage.error(err.message || '收藏操作失败');
  } finally {
    favLoadingId.value = null;
  }
}

watch(activeTab, (tab) => {
  if (tab === 'enrolled') fetchEnrolled();
  else if (tab === 'calendar') fetchCalendar();
  else if (tab === 'favorites') fetchFavorites();
  else if (tab === 'recent') fetchRecent();
});

watch(
  () => authStore.dataVersion,
  () => {
    fetchEnrolled();
    if (activeTab.value === 'calendar') fetchCalendar();
    if (activeTab.value === 'favorites') fetchFavorites();
    if (activeTab.value === 'recent') fetchRecent();
  }
);

onMounted(() => {
  fetchEnrolled();
  fetchCalendar();
});
</script>

<style scoped>
.tab-toolbar {
  padding: 12px 16px;
  margin-bottom: 12px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.count-hint {
  font-size: 13px;
  color: var(--cap-text-muted);
}

.empty-box {
  padding: 36px 20px;
}

.enrolled-list {
  overflow: hidden;
}

.enrolled-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px;
  padding: 16px 18px;
  border-bottom: 1px solid #f0f2f5;
}

.enrolled-row:last-child {
  border-bottom: none;
}

.enrolled-info.is-hidden {
  cursor: default;
}

.enrolled-info.is-hidden .enrolled-title {
  color: var(--cap-text-muted);
}

.hidden-detail {
  color: var(--cap-warning);
  font-size: 12px;
}

.date-block {
  width: 112px;
  flex-shrink: 0;
  border-right: 1px solid #eef0f4;
  padding-right: 14px;
}

.date-day {
  font-size: 16px;
  font-weight: 600;
  color: var(--cap-primary);
}

.date-time {
  font-size: 12px;
  color: var(--cap-text-muted);
  margin-top: 2px;
}

.enrolled-info {
  flex: 1 1 280px;
  cursor: pointer;
}

.enrolled-info:hover .enrolled-title {
  color: var(--cap-primary);
}

.enrolled-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}

.enrolled-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--cap-text);
}

.enrolled-meta {
  font-size: 13px;
  color: var(--cap-text-secondary);
}

.enrolled-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
