<template>
  <div class="filter-bar">
    <div class="filter-group">
      <div class="filter-item">
        <label for="status-select" class="filter-label">状态:</label>
        <select
          id="status-select"
          v-model="localFilters.status"
          class="filter-select"
          @change="handleFilterChange"
        >
          <option value="">全部状态</option>
          <option value="DRAFT">草稿</option>
          <option value="SUBMITTED">待审核</option>
          <option value="PLATFORM_REVIEW">平台审核</option>
          <option value="ACCOUNT_VERIFICATION">账户验证</option>
          <option value="APPROVED">已通过</option>
          <option value="REJECTED">已拒绝</option>
          <option value="CANCELLED">已取消</option>
        </select>
      </div>

      <div class="filter-item">
        <label for="merchant-type-select" class="filter-label">商家类型:</label>
        <select
          id="merchant-type-select"
          v-model="localFilters.merchantType"
          class="filter-select"
          @change="handleFilterChange"
        >
          <option value="">全部类型</option>
          <option value="COMPANY">企业</option>
          <option value="SOLE_PROPRIETOR">个体工商户</option>
          <option value="INDIVIDUAL">个人</option>
        </select>
      </div>

      <div class="filter-item search-item">
        <label for="keyword-input" class="filter-label">关键词:</label>
        <input
          id="keyword-input"
          v-model="localFilters.keyword"
          type="text"
          class="filter-input"
          placeholder="搜索申请人、店铺名称等"
          @keyup.enter="handleSearch"
        />
      </div>

      <div class="filter-actions">
        <button
          type="button"
          class="btn btn-primary"
          @click="handleSearch"
        >
          搜索
        </button>
        <button
          type="button"
          class="btn btn-secondary"
          @click="handleReset"
        >
          重置
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, watch } from 'vue'

interface Filters {
  status?: string
  merchantType?: string
  keyword?: string
}

interface Props {
  filters: Filters
}

const props = defineProps<Props>()

const emit = defineEmits<{
  'update:filters': [filters: Filters]
  search: []
  reset: []
}>()

// 本地筛选条件
const localFilters = reactive<Filters>({ ...props.filters })

// 监听外部 filters 变化，同步到本地
watch(() => props.filters, (newFilters) => {
  Object.assign(localFilters, newFilters)
}, { deep: true })

// 处理筛选条件变化
const handleFilterChange = () => {
  emit('update:filters', { ...localFilters })
}

// 处理搜索
const handleSearch = () => {
  emit('search')
}

// 处理重置
const handleReset = () => {
  Object.assign(localFilters, {})
  emit('reset')
}
</script>

<style scoped>
.filter-bar {
  background: #f8f9fa;
  border: 1px solid #e9ecef;
  border-radius: 8px;
  padding: 16px;
  margin-bottom: 20px;
}

.filter-group {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  align-items: end;
}

.filter-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.filter-item.search-item {
  flex: 1;
  min-width: 200px;
}

.filter-label {
  font-size: 14px;
  font-weight: 500;
  color: #495057;
}

.filter-select,
.filter-input {
  padding: 8px 12px;
  border: 1px solid #ced4da;
  border-radius: 4px;
  font-size: 14px;
  color: #495057;
  background: white;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}

.filter-select:focus,
.filter-input:focus {
  outline: none;
  border-color: #007bff;
  box-shadow: 0 0 0 2px rgba(0, 123, 255, 0.25);
}

.filter-select {
  min-width: 120px;
}

.filter-input {
  width: 100%;
}

.filter-actions {
  display: flex;
  gap: 8px;
}

.btn {
  padding: 8px 16px;
  border: 1px solid transparent;
  border-radius: 4px;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
}

.btn-primary {
  background: #007bff;
  color: white;
  border-color: #007bff;
}

.btn-primary:hover {
  background: #0056b3;
  border-color: #004085;
}

.btn-secondary {
  background: #6c757d;
  color: white;
  border-color: #6c757d;
}

.btn-secondary:hover {
  background: #545b62;
  border-color: #4e555b;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .filter-group {
    flex-direction: column;
    align-items: stretch;
  }

  .filter-item.search-item {
    min-width: auto;
  }

  .filter-actions {
    justify-content: center;
  }
}
</style>