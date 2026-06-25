<template>
  <div class="pagination-controls pagination-elementplus">
    <el-pagination
      background
      :total="total"
      :page-sizes="pageSizes"
      :pager-count="pagerCount"
      :disabled="disabled"
      v-model:current-page="localCurrent"
      v-model:page-size="localPageSize"
      layout="sizes, prev, pager, next, jumper, ->, total"
      prev-text="上一页"
      next-text="下一页"
      @current-change="onCurrentChange"
      @size-change="onSizeChange"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'

interface Props {
  current: number
  pageSize: number
  total: number
  disabled?: boolean
}

const props = defineProps<Props>()

const emit = defineEmits<{
  'update:current': [page: number]
  'update:page-size': [size: number]
  change: [page: number]
  'size-change': [size: number]
}>()

// 本地状态，绑定到 el-pagination 的 v-model
const localCurrent = ref(props.current)
const localPageSize = ref(props.pageSize)

// 配置 Element Plus 分页展示行为
const pageSizes = [10, 20, 50]
const pagerCount = 7

// 监听 props 并同步本地状态
watch(() => props.current, (v) => {
  localCurrent.value = v
})

watch(() => props.pageSize, (v) => {
  localPageSize.value = v
})

// 当 el-pagination 的 current 改变时，向外发出兼容事件
const onCurrentChange = (page: number) => {
  emit('update:current', page)
  emit('change', page)
}

// 当 el-pagination 的 pageSize 改变时，向外发出兼容事件
const onSizeChange = (size: number) => {
  emit('update:page-size', size)
  emit('size-change', size)
}
</script>

<style scoped>
.pagination-controls {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 16px 20px;
  background: #f8f9fa;
  border: 1px solid #e9ecef;
  border-radius: 8px;
  margin-top: 20px;
}

.page-size-selector {
  display: flex;
  align-items: center;
  gap: 8px;
}

.page-size-label {
  font-size: 14px;
  color: #495057;
  font-weight: 500;
}

.page-size-select {
  padding: 4px 8px;
  border: 1px solid #ced4da;
  border-radius: 4px;
  font-size: 14px;
  color: #495057;
  background: white;
  min-width: 60px;
}

.pagination-info {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}

.total-info,
.page-info {
  font-size: 14px;
  color: #6c757d;
}

.page-info {
  font-weight: 500;
  color: #495057;
}

.pagination-buttons {
  display: flex;
  align-items: center;
  gap: 4px;
}

.quick-jumper {
  display: flex;
  align-items: center;
  gap: 8px;
}

.jumper-label {
  font-size: 14px;
  color: #495057;
}

.jumper-input {
  width: 60px;
  padding: 4px 8px;
  border: 1px solid #ced4da;
  border-radius: 4px;
  font-size: 14px;
  text-align: center;
}

.jumper-input-custom {
  width: 60px;
  padding: 4px 8px;
  border: 1px solid #ced4da;
  border-radius: 4px;
  font-size: 14px;
  text-align: center;
  margin: 0 8px;
}

/* 新增布局样式：分页行的左右分区 */
.pagination-row {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
  width: 100%;
}

.page-size-select-custom {
  flex: 0 0 auto;
}

.pagination-center {
  flex: 1 1 auto;
  display: flex;
  justify-content: center;
  align-items: center;
}

.pagination-right {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 12px;
}

.total-text {
  color: #6c757d;
  font-size: 14px;
}

.btn {
  padding: 6px 12px;
  border: 1px solid transparent;
  border-radius: 4px;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
  background: white;
  color: #495057;
  text-decoration: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 32px;
}

.btn:hover:not(:disabled) {
  background: #e9ecef;
}

.btn:disabled {
  cursor: not-allowed;
  opacity: 0.6;
  background: #f8f9fa;
  color: #6c757d;
}

.btn-primary {
  background: #007bff;
  color: white;
  border-color: #007bff;
}

.btn-primary:hover:not(:disabled) {
  background: #0056b3;
  border-color: #004085;
}

.btn-outline {
  background: white;
  color: #007bff;
  border-color: #007bff;
}

.btn-outline:hover:not(:disabled) {
  background: #007bff;
  color: white;
}

.btn-sm {
  padding: 4px 8px;
  font-size: 12px;
  min-width: 28px;
}

.btn-ellipsis {
  background: transparent;
  border: none;
  cursor: default;
  color: #6c757d;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .pagination-controls {
    flex-direction: column;
    align-items: stretch;
    gap: 12px;
  }

  .pagination-buttons {
    justify-content: center;
    flex-wrap: wrap;
  }

  .quick-jumper {
    justify-content: center;
  }

  .pagination-info {
    order: -1;
    align-items: center;
  }

  .page-size-selector {
    justify-content: center;
  }
}

@media (max-width: 480px) {
  .pagination-buttons {
    gap: 2px;
  }

  .btn {
    padding: 4px 8px;
    font-size: 12px;
    min-width: 28px;
  }

  .quick-jumper {
    flex-direction: column;
    gap: 4px;
  }

  .jumper-input {
    width: 50px;
  }
}
</style>