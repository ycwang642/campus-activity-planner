<template>
  <article class="activity-card section-card" @click="goDetail">
    <div class="cover-box">
      <img
        v-if="!imgError"
        :src="activity.imageUrl"
        :alt="activity.title"
        class="cover-img"
        loading="lazy"
        @error="imgError = true"
      />
      <div v-else class="cover-fallback">
        <span>{{ activity.category }}</span>
      </div>

      <div class="cover-badges">
        <span
          v-if="activity.status !== 'UPCOMING'"
          class="corner-tag"
          :class="`tag-${activity.status?.toLowerCase()}`"
        >
          {{ statusLabel }}
        </span>
        <span v-if="activity.registered" class="corner-tag tag-registered">已报名</span>
      </div>
    </div>

    <div class="card-body">
      <div class="card-meta-line">
        <span>{{ activity.college }}</span>
        <span class="dot">·</span>
        <span>{{ activity.category }}</span>
      </div>

      <h3 class="card-title" :title="activity.title">{{ activity.title }}</h3>

      <div class="card-info">
        <div class="info-row">时间：{{ formatShanghaiRange(activity.startAt, activity.endAt) }}</div>
        <div class="info-row">地点：{{ activity.location }}</div>
        <div v-if="activity.lastViewedAt" class="info-row viewed-row">
          浏览于 {{ formatShanghaiDateTime(activity.lastViewedAt) }}
        </div>
      </div>

      <div class="card-footer">
        <div class="capacity-text">
          <template v-if="activity.capacity !== null">
            已报名 {{ activity.registrationCount }} / {{ activity.capacity }}
          </template>
          <template v-else>
            已报名 {{ activity.registrationCount }} 人 · 不限名额
          </template>
          <span v-if="!activity.registered && !activity.registrationOpen" class="closed-hint">
            （{{ activity.registrationClosedReason === 'REGISTRATION_FULL' ? '已满' : '已截止' }}）
          </span>
        </div>

        <button
          type="button"
          class="fav-link"
          :class="{ 'is-favorited': activity.favorited }"
          :disabled="favLoading"
          @click.stop="emit('toggle-favorite', activity)"
        >
          {{ activity.favorited ? '已收藏' : '收藏' }}
        </button>
      </div>
    </div>
  </article>
</template>

<script setup>
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import { formatShanghaiDateTime, formatShanghaiRange } from '../utils/time.js';

const props = defineProps({
  activity: {
    type: Object,
    required: true,
  },
  favLoading: {
    type: Boolean,
    default: false,
  },
});

const emit = defineEmits(['toggle-favorite']);
const router = useRouter();
const imgError = ref(false);

const statusLabel = computed(() => {
  switch (props.activity.status) {
    case 'UPCOMING':
      return '即将开始';
    case 'ONGOING':
      return '进行中';
    case 'ENDED':
      return '已结束';
    default:
      return props.activity.status || '';
  }
});

function goDetail() {
  router.push(`/activities/${props.activity.id}`);
}
</script>

<style scoped>
.activity-card {
  overflow: hidden;
  display: flex;
  flex-direction: column;
  cursor: pointer;
  transition: border-color 0.15s ease;
}

.activity-card:hover {
  border-color: var(--cap-border-strong);
}

.activity-card:hover .card-title {
  color: var(--cap-primary);
}

.cover-box {
  position: relative;
  aspect-ratio: 16 / 9;
  background: #ece8df;
  overflow: hidden;
}

.cover-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.cover-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  font-weight: 600;
  color: var(--cap-text-secondary);
}

.cover-badges {
  position: absolute;
  top: 8px;
  left: 8px;
  display: flex;
  gap: 6px;
}

.corner-tag {
  padding: 2px 8px;
  border-radius: 3px;
  font-size: 12px;
  font-weight: 500;
}

.tag-ongoing {
  background: rgba(42, 123, 82, 0.92);
  color: #fff;
}

.tag-ended {
  background: rgba(47, 54, 64, 0.84);
  color: #fff;
}

.tag-registered {
  background: rgba(255, 255, 255, 0.95);
  color: var(--cap-success);
  border: 1px solid #b7dec9;
}

.card-body {
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  flex: 1;
  gap: 8px;
}

.card-meta-line {
  font-size: 12px;
  color: var(--cap-text-muted);
}

.dot {
  margin: 0 5px;
}

.card-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--cap-text);
  transition: color 0.15s ease;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.card-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
  color: var(--cap-text-secondary);
}

.info-row {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.viewed-row {
  color: var(--cap-primary);
  font-size: 12px;
}

.card-footer {
  margin-top: auto;
  padding-top: 10px;
  border-top: 1px solid #f0f2f5;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 12px;
}

.capacity-text {
  color: var(--cap-text-muted);
}

.closed-hint {
  color: var(--cap-warning);
}

.fav-link {
  border: 1px solid var(--cap-border);
  background: #fff;
  color: var(--cap-text-secondary);
  border-radius: 4px;
  padding: 2px 10px;
  font-size: 12px;
  cursor: pointer;
}

.fav-link:hover {
  border-color: var(--cap-primary);
  color: var(--cap-primary);
}

.fav-link.is-favorited {
  background: #fdf6ec;
  border-color: #e6c697;
  color: #9a5b13;
}
</style>
