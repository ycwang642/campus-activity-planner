<template>
  <div class="calendar-card section-card">
    <div class="calendar-header">
      <strong class="calendar-title">{{ year }} 年 {{ month }} 月</strong>
      <div class="calendar-controls">
        <el-button size="small" @click="shiftMonth(-1)">上个月</el-button>
        <el-button size="small" @click="goToday">本月</el-button>
        <el-button size="small" @click="shiftMonth(1)">下个月</el-button>
      </div>
    </div>

    <div v-loading="loading" class="calendar-grid">
      <div v-for="w in WEEKDAYS" :key="w" class="weekday-cell">{{ w }}</div>

      <div
        v-for="cell in cells"
        :key="cell.key"
        class="day-cell"
        :class="{
          'is-other-month': !cell.inMonth,
          'is-today': cell.dateKey === todayKey,
        }"
      >
        <div class="day-number">{{ cell.day }}</div>
        <div class="day-events">
          <template v-for="act in cell.events" :key="act.id">
            <button
              v-if="isPublished(act)"
              type="button"
              class="event-chip"
              :class="`chip-${act.status?.toLowerCase()}`"
              :title="`${formatShanghaiTime(act.startAt)} ${act.title}`"
              @click="router.push(`/activities/${act.id}`)"
            >
              <span class="chip-time">{{ formatShanghaiTime(act.startAt) }}</span>
              <span class="chip-title">{{ act.title }}</span>
            </button>
            <span
              v-else
              class="event-chip is-hidden"
              :class="`chip-${act.status?.toLowerCase()}`"
              :title="`${formatShanghaiTime(act.startAt)} ${act.title}（${publicationLabel(act.publicationStatus)}）`"
              aria-disabled="true"
            >
              <span class="chip-time">{{ formatShanghaiTime(act.startAt) }}</span>
              <span class="chip-title">{{ act.title }}（{{ publicationLabel(act.publicationStatus) }}）</span>
            </span>
          </template>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue';
import { useRouter } from 'vue-router';
import { formatShanghaiTime, getShanghaiDateKey, getShanghaiTodayParts } from '../utils/time.js';

const WEEKDAYS = ['一', '二', '三', '四', '五', '六', '日'];

const props = defineProps({
  year: { type: Number, required: true },
  month: { type: Number, required: true },
  activities: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
});

const emit = defineEmits(['change-month']);
const router = useRouter();
const todayKey = getShanghaiTodayParts().dateKey;

function isPublished(activity) {
  return activity.publicationStatus === 'PUBLISHED';
}

function publicationLabel(status) {
  return status === 'DRAFT' ? '暂未发布' : '已下架';
}

const eventsByDate = computed(() => {
  const map = new Map();
  for (const act of props.activities) {
    const key = getShanghaiDateKey(act.startAt);
    if (!key) continue;
    if (!map.has(key)) map.set(key, []);
    map.get(key).push(act);
  }
  return map;
});

const cells = computed(() => {
  const firstDay = new Date(Date.UTC(props.year, props.month - 1, 1));
  const jsDay = firstDay.getUTCDay();
  const offset = (jsDay + 6) % 7;
  const daysInMonth = new Date(Date.UTC(props.year, props.month, 0)).getUTCDate();
  const prevMonthDays = new Date(Date.UTC(props.year, props.month - 1, 0)).getUTCDate();

  const totalCells = Math.ceil((offset + daysInMonth) / 7) * 7;
  const list = [];
  const pad = (n) => String(n).padStart(2, '0');

  for (let i = 0; i < totalCells; i += 1) {
    let cellYear = props.year;
    let cellMonth = props.month;
    let day = 1;
    let inMonth = true;

    if (i < offset) {
      inMonth = false;
      day = prevMonthDays - offset + i + 1;
      cellMonth = props.month === 1 ? 12 : props.month - 1;
      cellYear = props.month === 1 ? props.year - 1 : props.year;
    } else if (i >= offset + daysInMonth) {
      inMonth = false;
      day = i - (offset + daysInMonth) + 1;
      cellMonth = props.month === 12 ? 1 : props.month + 1;
      cellYear = props.month === 12 ? props.year + 1 : props.year;
    } else {
      day = i - offset + 1;
    }

    const dateKey = `${cellYear}-${pad(cellMonth)}-${pad(day)}`;
    list.push({
      key: `${dateKey}-${i}`,
      day,
      inMonth,
      dateKey,
      events: inMonth ? eventsByDate.value.get(dateKey) || [] : [],
    });
  }
  return list;
});

function shiftMonth(delta) {
  let nextMonth = props.month + delta;
  let nextYear = props.year;
  if (nextMonth < 1) {
    nextMonth = 12;
    nextYear -= 1;
  } else if (nextMonth > 12) {
    nextMonth = 1;
    nextYear += 1;
  }
  emit('change-month', { year: nextYear, month: nextMonth });
}

function goToday() {
  const today = getShanghaiTodayParts();
  emit('change-month', { year: today.year, month: today.month });
}
</script>

<style scoped>
.calendar-card {
  padding: 16px;
}

.calendar-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.calendar-title {
  font-size: 16px;
  font-weight: 600;
}

.calendar-grid {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  border-top: 1px solid var(--cap-border);
  border-left: 1px solid var(--cap-border);
}

.weekday-cell {
  background: var(--cap-surface-soft);
  padding: 8px;
  text-align: center;
  font-size: 13px;
  font-weight: 500;
  color: var(--cap-text-secondary);
  border-right: 1px solid var(--cap-border);
  border-bottom: 1px solid var(--cap-border);
}

.day-cell {
  min-height: 98px;
  padding: 6px;
  background: #fff;
  border-right: 1px solid var(--cap-border);
  border-bottom: 1px solid var(--cap-border);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.day-cell.is-other-month {
  background: #fafafa;
  color: #b5bcc7;
}

.day-cell.is-today {
  background: #f3f7fc;
}

.day-number {
  font-size: 12px;
  font-weight: 600;
}

.day-cell.is-today .day-number {
  color: var(--cap-primary);
}

.day-events {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.event-chip {
  border: none;
  border-radius: 3px;
  padding: 3px 5px;
  text-align: left;
  font-size: 12px;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 4px;
  background: #e9eff7;
  color: var(--cap-primary);
  width: 100%;
  overflow: hidden;
}

.event-chip.chip-ongoing {
  background: #e6f4ec;
  color: var(--cap-success);
}

.event-chip.chip-ended {
  background: #eef0f4;
  color: var(--cap-text-muted);
}

.event-chip.is-hidden {
  background: #f5f6f8;
  color: var(--cap-text-muted);
  cursor: default;
}

.chip-time {
  font-weight: 600;
  flex-shrink: 0;
}

.chip-title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 768px) {
  .day-cell {
    min-height: 70px;
    padding: 4px;
  }

  .chip-time {
    display: none;
  }
}
</style>
