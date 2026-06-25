<template>
  <router-view />
</template>

<script setup lang="ts">
// App component
</script>

<style>
/* 全局样式 */
* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

html, body {
  height: 100%;
  font-family: 'Helvetica Neue', Helvetica, 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei', '微软雅黑', Arial, sans-serif;
  margin: 0;
  padding: 0;
  border: none;
  outline: none;
}

#app {
  height: 100vh;
  overflow: hidden;
  border: none;
  outline: none;
  margin: 0;
  padding: 0;
}

/* Element Plus 样式覆盖 */
.el-menu-item:hover {
  background-color: #1890ff !important;
}

.el-menu-item.is-active {
  background-color: #1890ff !important;
  color: white !important;
}

/* 表格样式 */
.el-table {
  border-radius: 8px;
}

.el-table th {
  background-color: #fafafa;
  color: #606266;
  font-weight: 600;
}

/* 按钮样式 */
.el-button--primary {
  background-color: #1890ff;
  border-color: #1890ff;
}

.el-button--primary:hover {
  background-color: #40a9ff;
  border-color: #40a9ff;
}

/* 表单样式 */
.el-form-item__label {
  font-weight: 500;
}

/* 卡片样式 */
.el-card {
  border-radius: 8px;
  box-shadow: 0 2px 12px 0 rgba(0, 0, 0, 0.1);
}

/* 输入框样式 */
.el-input__wrapper {
  border-radius: 6px;
}

/* 标签样式 */
.el-tag {
  border-radius: 4px;
}

/* 移除所有可能的底部边框 */
.el-container, .el-main, .el-aside, .el-header {
  border-bottom: none !important;
}

/* 确保页面底部没有边框 */
body {
  border-bottom: none !important;
  margin-bottom: 0 !important;
  padding-bottom: 0 !important;
}
</style>
