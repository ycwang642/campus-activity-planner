<template>
  <div class="home-view">
    <section v-if="hasReminders" class="reminder-bar section-card">
      <div class="reminder-main">
        <span class="reminder-label">近期日程</span>
        <div class="reminder-items">
          <button
            v-for="item in reminderList"
            :key="item.id"
            type="button"
            class="reminder-item"
            :class="{ 'is-hidden': !isPublished(item) }"
            :disabled="!isPublished(item)"
            @click="openReminder(item)"
          >
            <span class="day-prefix">{{ item.dayLabel }}</span>
            <span>{{ formatShanghaiTime(item.startAt) }}</span>
            <strong>{{ item.title }}</strong>
            <span class="loc">（{{ item.location }}）</span>
            <span v-if="!isPublished(item)" class="reminder-status">
              {{ publicationLabel(item.publicationStatus) }}
            </span>
          </button>
        </div>
      </div>
      <router-link to="/my-activities" class="reminder-more">查看日程 →</router-link>
    </section>

    <FilterBar
      v-model="filters"
      :colleges="colleges"
      :categories="categories"
      @search="fetchActivities"
      @reset="resetFilters"
    />

    <el-alert
      v-if="loadError"
      :title="loadError"
      type="error"
      show-icon
      :closable="false"
      style="margin-bottom: 16px"
    />

    <div v-if="loading" class="activity-grid">
      <div v-for="n in 6" :key="n" class="section-card">
        <el-skeleton animated>
          <template #template>
            <el-skeleton-item variant="image" style="width: 100%; height: 170px" />
            <div style="padding: 14px">
              <el-skeleton-item variant="h3" style="width: 70%" />
              <el-skeleton-item variant="text" style="margin-top: 10px" />
              <el-skeleton-item variant="text" style="width: 55%; margin-top: 6px" />
            </div>
          </template>
        </el-skeleton>
      </div>
    </div>

    <div v-else-if="activities.length === 0" class="empty-box section-card">
      <el-empty description="没有符合当前条件的活动">
        <el-button @click="resetFilters">清空筛选条件</el-button>
      </el-empty>
    </div>

    <div v-else class="activity-grid">
      <ActivityCard
        v-for="item in activities"
        :key="item.id"
        :activity="item"
        :fav-loading="favLoadingId === item.id"
        @toggle-favorite="handleToggleFavorite"
      />
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import ActivityCard from '../components/ActivityCard.vue';
import FilterBar from '../components/FilterBar.vue';
import { activityApi } from '../api/endpoints.js';
import { authStore, bumpDataVersion } from '../stores/auth.js';
import { formatShanghaiTime } from '../utils/time.js';

const router = useRouter();

const loading = ref(true);
const loadError = ref('');
const favLoadingId = ref(null);
const activities = ref([]);
const colleges = ref([]);
const categories = ref([]);
const reminders = reactive({
  today: [],
  tomorrow: [],
});
let activitiesRequestId = 0;
let remindersRequestId = 0;

const filters = ref({
  keyword: '',
  college: '',
  category: '',
  status: '',
  sort: 'start_asc',
  fitSchedule: false,
});

const reminderList = computed(() => [
  ...reminders.today.map((item) => ({ ...item, dayLabel: '今天' })),
  ...reminders.tomorrow.map((item) => ({ ...item, dayLabel: '明天' })),
]);

const hasReminders = computed(() => reminderList.value.length > 0);

function isPublished(activity) {
  return activity.publicationStatus === 'PUBLISHED';
}

function publicationLabel(status) {
  return status === 'DRAFT' ? '暂未发布' : '已下架';
}

function openReminder(activity) {
  if (isPublished(activity)) {
    router.push(`/activities/${activity.id}`);
  }
}

async function fetchActivities() {
  const requestId = ++activitiesRequestId;
  loading.value = true;
  loadError.value = '';
  try {
    const res = await activityApi.list(filters.value);
    if (requestId !== activitiesRequestId) return;
    activities.value = res.items || [];
    colleges.value = res.colleges || [];
    categories.value = res.categories || [];
  } catch (err) {
    if (requestId !== activitiesRequestId) return;
    loadError.value = err.message || '加载活动列表失败';
  } finally {
    if (requestId === activitiesRequestId) loading.value = false;
  }
}

async function fetchReminders() {
  const requestId = ++remindersRequestId;
  try {
    const res = await activityApi.getReminders();
    if (requestId !== remindersRequestId) return;
    reminders.today = res.today || [];
    reminders.tomorrow = res.tomorrow || [];
  } catch {
    if (requestId !== remindersRequestId) return;
    reminders.today = [];
    reminders.tomorrow = [];
  }
}

function resetFilters() {
  filters.value = {
    keyword: '',
    college: '',
    category: '',
    status: '',
    sort: 'start_asc',
    fitSchedule: false,
  };
  fetchActivities();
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
  } catch (err) {
    ElMessage.error(err.message || '收藏操作失败');
  } finally {
    favLoadingId.value = null;
  }
}

watch(
  () => authStore.dataVersion,
  () => {
    fetchActivities();
    fetchReminders();
  }
);

onMounted(() => {
  fetchActivities();
  fetchReminders();
});
</script>

<style scoped>
.reminder-bar {
  padding: 10px 16px;
  margin-bottom: 14px;
  border-left: 3px solid var(--cap-primary);
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.reminder-main {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.reminder-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--cap-primary);
}

.reminder-items {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.reminder-item {
  border: 1px solid var(--cap-border);
  background: var(--cap-surface-soft);
  border-radius: 4px;
  padding: 3px 10px;
  font-size: 13px;
  color: var(--cap-text);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.reminder-item:hover {
  border-color: var(--cap-primary);
  color: var(--cap-primary);
}

.reminder-item.is-hidden {
  cursor: default;
  color: var(--cap-text-muted);
  background: #f5f6f8;
}

.reminder-item.is-hidden:hover {
  border-color: var(--cap-border);
  color: var(--cap-text-muted);
}

.day-prefix {
  color: var(--cap-primary);
  font-weight: 600;
}

.loc {
  color: var(--cap-text-muted);
  font-size: 12px;
}

.reminder-status {
  color: var(--cap-warning);
  font-size: 12px;
}

.reminder-more {
  font-size: 13px;
  color: var(--cap-primary);
}

.reminder-more:hover {
  text-decoration: underline;
}

.empty-box {
  padding: 36px 20px;
}
</style>
