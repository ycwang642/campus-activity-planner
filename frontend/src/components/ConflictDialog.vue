<template>
  <el-dialog
    :model-value="visible"
    title="活动时间冲突提示"
    width="460px"
    @update:model-value="emit('update:visible', $event)"
  >
    <p class="conflict-desc">
      当前活动与你已报名的以下活动时间重叠，确认仍要继续报名吗？
    </p>

    <ul class="conflict-list">
      <li v-for="item in conflicts" :key="item.id" class="conflict-item">
        <div>
          <div class="conflict-title">{{ item.title }}</div>
          <div class="conflict-time">{{ formatShanghaiRange(item.startAt, item.endAt) }}</div>
        </div>
        <el-button link type="primary" @click="goActivity(item.id)">查看</el-button>
      </li>
    </ul>

    <template #footer>
      <el-button @click="emit('update:visible', false)">取消</el-button>
      <el-button type="primary" :loading="confirming" @click="emit('confirm')">
        仍要继续报名
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { useRouter } from 'vue-router';
import { formatShanghaiRange } from '../utils/time.js';

defineProps({
  visible: { type: Boolean, default: false },
  conflicts: { type: Array, default: () => [] },
  confirming: { type: Boolean, default: false },
});

const emit = defineEmits(['update:visible', 'confirm']);
const router = useRouter();

function goActivity(id) {
  emit('update:visible', false);
  router.push(`/activities/${id}`);
}
</script>

<style scoped>
.conflict-desc {
  margin: 0 0 12px;
  font-size: 14px;
  color: var(--cap-text-secondary);
}

.conflict-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.conflict-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 4px;
  background: #fdf6ec;
  border: 1px solid #f0dcc0;
}

.conflict-title {
  font-weight: 600;
  font-size: 14px;
  color: var(--cap-text);
}

.conflict-time {
  font-size: 12px;
  color: var(--cap-text-secondary);
  margin-top: 2px;
}
</style>
