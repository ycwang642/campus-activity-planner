<template>
  <section class="filter-bar section-card">
    <div class="category-row">
      <div class="category-tabs">
        <button
          type="button"
          class="cat-tab"
          :class="{ 'is-active': !modelValue.category }"
          @click="updateAndSearch('category', '')"
        >
          全部活动
        </button>
        <button
          v-for="cat in categories"
          :key="cat"
          type="button"
          class="cat-tab"
          :class="{ 'is-active': modelValue.category === cat }"
          @click="updateAndSearch('category', cat)"
        >
          {{ cat }}
        </button>
      </div>

      <div class="search-box">
        <el-input
          :model-value="modelValue.keyword"
          placeholder="搜索活动名称"
          clearable
          size="default"
          @update:model-value="updateField('keyword', $event)"
          @keyup.enter="emit('search')"
          @clear="emit('search')"
        />
        <el-button type="primary" @click="emit('search')">搜索</el-button>
      </div>
    </div>

    <div class="filter-row">
      <div class="filter-controls">
        <el-select
          :model-value="modelValue.college"
          placeholder="全部学院"
          clearable
          size="small"
          class="filter-select"
          @update:model-value="updateAndSearch('college', $event)"
        >
          <el-option v-for="c in colleges" :key="c" :label="c" :value="c" />
        </el-select>

        <el-select
          :model-value="modelValue.status"
          placeholder="全部时段"
          clearable
          size="small"
          class="filter-select-sm"
          @update:model-value="updateAndSearch('status', $event)"
        >
          <el-option label="即将开始" value="UPCOMING" />
          <el-option label="进行中" value="ONGOING" />
          <el-option label="已结束" value="ENDED" />
        </el-select>

        <el-select
          :model-value="modelValue.sort"
          size="small"
          class="filter-select-sm"
          @update:model-value="updateAndSearch('sort', $event)"
        >
          <el-option label="按开始时间正序" value="start_asc" />
          <el-option label="按开始时间倒序" value="start_desc" />
          <el-option label="按报名人数优先" value="popular_desc" />
        </el-select>

        <el-checkbox
          :model-value="modelValue.fitSchedule"
          size="small"
          @update:model-value="updateAndSearch('fitSchedule', $event)"
        >
          只看可报且不冲突
        </el-checkbox>
      </div>

      <button
        v-if="hasActiveFilter"
        type="button"
        class="reset-link"
        @click="emit('reset')"
      >
        重置筛选
      </button>
    </div>
  </section>
</template>

<script setup>
import { computed } from 'vue';

const props = defineProps({
  modelValue: {
    type: Object,
    required: true,
  },
  colleges: {
    type: Array,
    default: () => [],
  },
  categories: {
    type: Array,
    default: () => [],
  },
});

const emit = defineEmits(['update:modelValue', 'search', 'reset']);

const hasActiveFilter = computed(
  () =>
    Boolean(
      props.modelValue.keyword ||
        props.modelValue.college ||
        props.modelValue.category ||
        props.modelValue.status ||
        props.modelValue.fitSchedule ||
        props.modelValue.sort !== 'start_asc'
    )
);

function updateField(key, value) {
  emit('update:modelValue', {
    ...props.modelValue,
    [key]: value ?? '',
  });
}

function updateAndSearch(key, value) {
  emit('update:modelValue', {
    ...props.modelValue,
    [key]: value ?? '',
  });
  emit('search');
}
</script>

<style scoped>
.filter-bar {
  padding: 14px 16px;
  margin-bottom: 18px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.category-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.category-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.cat-tab {
  border: none;
  background: transparent;
  padding: 5px 12px;
  border-radius: 4px;
  font-size: 14px;
  color: var(--cap-text-secondary);
  cursor: pointer;
}

.cat-tab:hover {
  background: var(--cap-surface-soft);
  color: var(--cap-primary);
}

.cat-tab.is-active {
  background: var(--cap-primary);
  color: #fff;
  font-weight: 500;
}

.search-box {
  display: flex;
  gap: 8px;
  width: 280px;
}

.filter-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding-top: 10px;
  border-top: 1px solid #f0f2f5;
}

.filter-controls {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.filter-select {
  width: 165px;
}

.filter-select-sm {
  width: 138px;
}

.reset-link {
  border: none;
  background: none;
  padding: 0;
  font-size: 12px;
  color: var(--cap-primary);
  cursor: pointer;
}

.reset-link:hover {
  text-decoration: underline;
}

@media (max-width: 720px) {
  .search-box {
    width: 100%;
  }

  .filter-select,
  .filter-select-sm {
    width: 100%;
  }
}
</style>
