<template>
  <div class="rate-limit-container">
    <!-- 统计卡片 -->
    <el-row :gutter="20" class="stats-row">
      <el-col :span="6">
        <el-card class="stat-card stat-total">
          <div class="stat-content">
            <div class="stat-icon">
              <UserOutlined />
            </div>
            <div class="stat-info">
              <div class="stat-value">{{ stats.totalUsers }}</div>
              <div class="stat-label">总用户数</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card class="stat-card stat-active">
          <div class="stat-content">
            <div class="stat-icon">
              <WarningOutlined />
            </div>
            <div class="stat-info">
              <div class="stat-value">{{ stats.activeRateLimits }}</div>
              <div class="stat-label">生效中</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card class="stat-card stat-normal">
          <div class="stat-content">
            <div class="stat-icon">
              <CheckCircleOutlined />
            </div>
            <div class="stat-info">
              <div class="stat-value">{{ stats.normalUsers }}</div>
              <div class="stat-label">正常用户</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card class="stat-card stat-blocked">
          <div class="stat-content">
            <div class="stat-icon">
              <StopOutlined />
            </div>
            <div class="stat-info">
              <div class="stat-value">{{ stats.blockedUsers }}</div>
              <div class="stat-label">完全限制</div>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 搜索栏 -->
    <el-card class="search-card">
      <el-form :inline="true" :model="searchForm" class="search-form">
        <el-form-item label="关键词">
          <el-input v-model="searchForm.keyword" placeholder="用户名/昵称" clearable style="width: 150px" />
        </el-form-item>
        <el-form-item label="限流状态">
          <el-select v-model="searchForm.rateLimitStatus" placeholder="全部" clearable style="width: 140px">
            <el-option label="全部" :value="null" />
            <el-option label="正常" value="normal" />
            <el-option label="限流中" value="limited" />
          </el-select>
        </el-form-item>
        <el-form-item label="用户状态">
          <el-select v-model="searchForm.status" placeholder="全部" clearable style="width: 120px">
            <el-option label="全部" :value="null" />
            <el-option label="正常" :value="1" />
            <el-option label="禁用" :value="0" />
            <el-option label="待审核" :value="2" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch" :loading="loading">搜索</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 用户列表 -->
    <el-card class="table-card">
      <template #header>
        <div class="card-header">
          <div>
            <span>用户列表</span>
          </div>
          <span>共 {{ total }} 条</span>
        </div>
      </template>

      <!-- 表格 -->
      <div class="table-wrapper">
        <el-table
          v-loading="loading"
          :data="users"
          stripe
          border
          fit
          style="width: 100%; flex: 1;"
        >
          <el-table-column prop="id" label="ID" min-width="80" align="center" />
          <el-table-column prop="username" label="用户名" min-width="120" show-overflow-tooltip />
          <el-table-column prop="nickname" label="昵称" min-width="120" show-overflow-tooltip>
            <template #default="{ row }">
              <span v-if="row.nickname">{{ row.nickname }}</span>
              <span v-else class="text-gray">-</span>
            </template>
          </el-table-column>
          <el-table-column prop="avatar" label="头像" min-width="60" align="center">
            <template #default="{ row }">
              <el-avatar
                v-if="row.avatar"
                :src="row.avatar"
                :size="32"
                class="clickable-avatar"
                @click="showAvatarModal(row.avatar)"
              />
              <el-avatar
                v-else
                :size="32"
                style="background: #409eff; cursor: pointer"
                @click="showAvatarModal(null)"
              >{{ (row.nickname || row.username || 'U').charAt(0).toUpperCase() }}</el-avatar>
            </template>
          </el-table-column>
          <el-table-column prop="gender" label="性别" min-width="60" align="center">
            <template #default="{ row }">
              <span v-if="row.gender === 1">男</span>
              <span v-else-if="row.gender === 2">女</span>
              <span v-else class="text-gray">-</span>
            </template>
          </el-table-column>
          <el-table-column prop="location" label="地区" min-width="100" show-overflow-tooltip>
            <template #default="{ row }">
              <span v-if="row.location">{{ row.location }}</span>
              <span v-else class="text-gray">-</span>
            </template>
          </el-table-column>
          <el-table-column prop="videoCount" label="视频数" min-width="80" align="center">
            <template #default="{ row }">
              {{ row.videoCount || 0 }}
            </template>
          </el-table-column>
          <el-table-column prop="followerCount" label="粉丝" min-width="80" align="center">
            <template #default="{ row }">
              {{ formatNumber(row.followerCount) }}
            </template>
          </el-table-column>
          <el-table-column prop="status" label="用户状态" min-width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="getStatusTagType(row.status)" size="small">
                {{ getStatusText(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="rateLimitLevel" label="限流等级" min-width="140" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.hasRateLimit && row.rateLimitActive === 1" :type="getLevelTagType(row.rateLimitLevel)" size="small">
                {{ getLevelText(row.rateLimitLevel) }} ({{ row.rateLimitLevel }})
              </el-tag>
              <el-tag v-else type="success" size="small">
                正常 (1.0)
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="rateLimitReason" label="限流原因" min-width="120" show-overflow-tooltip>
            <template #default="{ row }">
              <span v-if="row.hasRateLimit && row.rateLimitActive === 1 && row.rateLimitReason">{{ row.rateLimitReason }}</span>
              <span v-else class="text-gray">-</span>
            </template>
          </el-table-column>
          <el-table-column prop="createdAt" label="注册时间" min-width="160" align="center">
            <template #default="{ row }">
              {{ formatDate(row.createdAt) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="220" fixed="right" :resizable="false" align="center">
            <template #default="{ row }">
              <el-button type="warning" link @click="openEditDialog(row)">
                编辑
              </el-button>
              <el-button type="primary" link @click="openSetRateLimitDialog(row)">
                {{ row.hasRateLimit && row.rateLimitActive === 1 ? '编辑限流' : '设置限流' }}
              </el-button>
              <el-button
                v-if="row.hasRateLimit && row.rateLimitActive === 1"
                type="success"
                link
                @click="handleRemove(row)"
              >
                解除
              </el-button>
              <el-button
                v-if="row.status === 1"
                type="danger"
                link
                @click="handleBan(row)"
              >
                封禁
              </el-button>
              <el-button
                v-if="row.status === 0"
                type="success"
                link
                @click="handleUnban(row)"
              >
                解禁
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-card>

    <!-- 分页 -->
    <div class="pagination-wrapper" role="navigation" aria-label="分页">
      <PaginationControls
        :current="currentPage"
        :page-size="pageSize"
        :total="total"
        @update:current="handlePageChange"
        @update:page-size="handleSizeChange"
        @change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </div>

    <!-- 设置限流对话框 -->
    <el-dialog
      v-model="dialogVisible"
      title="设置用户限流"
      width="500px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="formData" :rules="formRules" label-width="100px">
        <el-form-item label="当前用户">
          <div class="user-info-display">
            <el-avatar v-if="formData.avatar" :src="formData.avatar" :size="40" />
            <el-avatar v-else :size="40" style="background: #409eff">{{ (formData.nickname || formData.username || 'U').charAt(0).toUpperCase() }}</el-avatar>
            <div class="user-info-text">
              <div class="username">{{ formData.username }}</div>
              <div class="nickname">{{ formData.nickname || '无昵称' }}</div>
            </div>
          </div>
        </el-form-item>
        <el-form-item label="限流等级" prop="rateLimitLevel">
          <el-select v-model="formData.rateLimitLevel" placeholder="请选择限流等级" style="width: 100%">
            <el-option label="正常 (100%) - 不限制" :value="1.0" />
            <el-option label="轻度 (80%) - 轻度限制" :value="0.8" />
            <el-option label="中度 (50%) - 中度限制" :value="0.5" />
            <el-option label="重度 (20%) - 重度限制" :value="0.2" />
            <el-option label="完全限制 (0%) - 禁止推荐" :value="0.0" />
          </el-select>
        </el-form-item>
        <el-form-item label="限流原因" prop="reason">
          <el-input
            v-model="formData.reason"
            type="textarea"
            :rows="3"
            placeholder="请输入限流原因（选填）"
          />
        </el-form-item>
        <el-form-item label="结束时间" prop="endedAt">
          <el-date-picker
            v-model="formData.endedAt"
            type="datetime"
            placeholder="选择结束时间（不选则为永久）"
            style="width: 100%"
            clearable
          />
        </el-form-item>
        <el-divider content-position="left">推荐权重说明</el-divider>
        <div class="level-description">
          <p><el-tag type="success" size="small">正常 (1.0)</el-tag> 推荐权重 100% - 不限制</p>
          <p><el-tag type="warning" size="small">轻度 (0.8)</el-tag> 推荐权重 80% - 轻度限制</p>
          <p><el-tag type="warning" size="small">中度 (0.5)</el-tag> 推荐权重 50% - 中度限制</p>
          <p><el-tag type="danger" size="small">重度 (0.2)</el-tag> 推荐权重 20% - 重度限制</p>
          <p><el-tag type="danger" size="small">完全限制 (0.0)</el-tag> 推荐权重 0% - 禁止推荐</p>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSubmit" :loading="loading">确定</el-button>
      </template>
    </el-dialog>

    <!-- 头像查看模态框 -->
    <el-dialog
      v-model="avatarModalVisible"
      title="头像预览"
      width="400px"
      :show-close="true"
      @close="closeAvatarModal"
    >
      <div class="avatar-viewer">
        <img
          v-if="currentAvatarUrl"
          :src="currentAvatarUrl"
          alt="头像"
          class="avatar-preview"
        />
        <div v-else class="avatar-placeholder">
          <el-avatar :size="120" style="background: #409eff">
            {{ currentAvatarInitial }}
          </el-avatar>
        </div>
      </div>
    </el-dialog>

    <!-- 编辑用户信息对话框 -->
    <el-dialog
      v-model="editDialogVisible"
      title="编辑用户信息"
      width="600px"
      :close-on-click-modal="false"
    >
      <el-form ref="editFormRef" :model="editFormData" :rules="editFormRules" label-width="90px">
        <!-- 用户基本信息 -->
        <div class="edit-user-header">
          <el-avatar
            v-if="editFormData.avatar || editFormData.currentAvatar"
            :src="editFormData.avatar || editFormData.currentAvatar"
            :size="64"
            class="edit-avatar clickable-avatar"
            @click="previewLargeAvatar"
          />
          <el-avatar v-else :size="64" style="background: #409eff">
            {{ (editFormData.nickname || editFormData.username || 'U').charAt(0).toUpperCase() }}
          </el-avatar>
          <div class="edit-user-info">
            <div class="edit-username">{{ editFormData.username }}</div>
            <div class="edit-userid">ID: {{ editFormData.id }}</div>
          </div>
        </div>

        <el-divider content-position="left">基本信息</el-divider>

        <el-row :gutter="20">
          <el-col :span="24">
            <el-form-item label="头像" prop="avatar">
              <div class="avatar-upload-wrapper">
                <el-upload
                  class="avatar-uploader"
                  :show-file-list="false"
                  :before-upload="beforeAvatarUpload"
                  :http-request="handleAvatarUpload"
                  accept="image/*"
                >
                  <img v-if="editFormData.avatar" :src="editFormData.avatar" class="avatar-preview-img" />
                  <el-icon v-else class="avatar-uploader-icon"><Plus /></el-icon>
                </el-upload>
                <div class="avatar-upload-tip">
                  <span>点击上传头像</span>
                  <span class="tip-text">支持 JPG、PNG 格式，文件小于 5MB</span>
                </div>
              </div>
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="昵称" prop="nickname">
              <el-input v-model="editFormData.nickname" placeholder="请输入昵称" clearable />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="性别" prop="gender">
              <el-select v-model="editFormData.gender" placeholder="请选择性别" style="width: 100%">
                <el-option label="不展示" :value="0" />
                <el-option label="男" :value="1" />
                <el-option label="女" :value="2" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="生日" prop="birthday">
              <el-date-picker
                v-model="editFormData.birthday"
                type="date"
                placeholder="选择生日"
                style="width: 100%"
                format="YYYY-MM-DD"
                value-format="YYYY-MM-DD"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="展示生日" prop="showBirthday">
              <el-switch
                v-model="editFormData.showBirthday"
                :active-value="1"
                :inactive-value="0"
                active-text="是"
                inactive-text="否"
              />
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="20">
          <el-col :span="24">
            <el-form-item label="地区" prop="location">
              <el-input v-model="editFormData.location" placeholder="请输入地区" clearable />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="个人简介" prop="signature">
          <el-input
            v-model="editFormData.signature"
            type="textarea"
            :rows="3"
            placeholder="请输入个人简介/签名"
            maxlength="200"
            show-word-limit
          />
        </el-form-item>

        <el-form-item label="背景封面">
          <div class="background-upload-wrapper">
            <el-upload
              class="background-uploader"
              :show-file-list="false"
              :before-upload="beforeBackgroundUpload"
              :http-request="handleBackgroundUpload"
              accept="image/*"
            >
              <img v-if="editFormData.backgroundCover" :src="editFormData.backgroundCover" class="background-preview-img" />
              <div v-else class="background-placeholder">
                <el-icon><Plus /></el-icon>
                <span>点击上传背景封面</span>
              </div>
            </el-upload>
            <div class="background-upload-tip">支持 JPG、PNG 格式，文件小于 10MB</div>
          </div>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="editDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleEditSubmit" :loading="editLoading">保存</el-button>
      </template>
    </el-dialog>

    <!-- 大头像预览对话框 -->
    <el-dialog
      v-model="largeAvatarVisible"
      title="头像预览"
      width="400px"
      :show-close="true"
    >
      <div class="avatar-viewer">
        <img
          v-if="editFormData.avatar || editFormData.currentAvatar"
          :src="editFormData.avatar || editFormData.currentAvatar"
          alt="头像"
          class="avatar-preview-large"
        />
        <div v-else class="no-avatar-tip">暂无头像</div>
      </div>
    </el-dialog>

    <!-- 头像预览对话框 -->
    <el-dialog
      v-model="editAvatarPreviewVisible"
      title="头像预览"
      width="400px"
      :show-close="true"
    >
      <div class="avatar-viewer">
        <img
          v-if="editFormData.avatar"
          :src="editFormData.avatar"
          alt="头像预览"
          class="avatar-preview"
        />
        <div v-else class="no-avatar-tip">暂无头像</div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  WarningOutlined,
  CheckCircleOutlined,
  UserOutlined,
  StopOutlined
} from '@ant-design/icons-vue'
import PaginationControls from '../components/PaginationControls.vue'

// API 地址
const USERS_API = '/api/admin/app-users'
const RATE_LIMIT_API = '/api/admin/user-rate-limit'

// 限流状态
const normal = 'normal'
const limited = 'limited'

// 接口定义
interface User {
  id: number
  username: string
  nickname: string
  avatar: string
  email: string
  phone: string
  gender: number
  location: string
  status: number
  followCount: number
  followerCount: number
  videoCount: number
  likeCount: number
  createdAt: string
  hasRateLimit: boolean
  rateLimitLevel: number
  rateLimitActive: number
  rateLimitReason: string
}

interface Stats {
  totalUsers: number
  activeRateLimits: number
  normalUsers: number
  blockedUsers: number
}

// 搜索表单
const searchForm = reactive({
  keyword: '',
  rateLimitStatus: null as string | null,
  status: null as number | null
})

// 状态
const loading = ref(false)
const users = ref<User[]>([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = ref(20)
const stats = ref<Stats>({
  totalUsers: 0,
  activeRateLimits: 0,
  normalUsers: 0,
  blockedUsers: 0
})

// 对话框
const dialogVisible = ref(false)
const avatarModalVisible = ref(false)
const currentAvatarUrl = ref<string | null>(null)
const currentAvatarInitial = ref('U')
const formRef = ref<FormInstance>()

// 编辑对话框
const editDialogVisible = ref(false)
const editAvatarPreviewVisible = ref(false)
const largeAvatarVisible = ref(false)
const editLoading = ref(false)
const avatarUploading = ref(false)
const backgroundUploading = ref(false)
const editFormRef = ref<FormInstance>()
const editFormData = reactive({
  id: 0,
  username: '',
  nickname: '',
  avatar: '',
  currentAvatar: '',
  signature: '',
  gender: 0 as number,
  birthday: '',
  location: '',
  showBirthday: 1 as number,
  backgroundCover: ''
})

const editFormRules: FormRules = {
  nickname: [
    { max: 50, message: '昵称不能超过50个字符', trigger: 'blur' }
  ],
  signature: [
    { max: 200, message: '简介不能超过200个字符', trigger: 'blur' }
  ],
  location: [
    { max: 100, message: '地区不能超过100个字符', trigger: 'blur' }
  ]
}
const formData = reactive({
  userId: 0,
  username: '',
  nickname: '',
  avatar: '',
  rateLimitLevel: 1.0,
  reason: '',
  endedAt: null as Date | null
})

const formRules: FormRules = {
  rateLimitLevel: [
    { required: true, message: '请选择限流等级', trigger: 'change' }
  ]
}

// 获取用户状态标签类型
const getStatusTagType = (status: number): string => {
  switch (status) {
    case 1:
      return 'success'
    case 0:
      return 'danger'
    case 2:
      return 'warning'
    case 3:
      return 'info'
    default:
      return 'info'
  }
}

// 获取用户状态文本
const getStatusText = (status: number): string => {
  switch (status) {
    case 1:
      return '正常'
    case 0:
      return '禁用'
    case 2:
      return '待审核'
    case 3:
      return '已注销'
    default:
      return '未知'
  }
}

// 获取限流等级显示文本
const getLevelText = (level: number): string => {
  switch (level) {
    case 1.0:
      return '正常'
    case 0.8:
      return '轻度'
    case 0.5:
      return '中度'
    case 0.2:
      return '重度'
    case 0.0:
      return '完全限制'
    default:
      return '未知'
  }
}

// 获取限流等级标签类型
const getLevelTagType = (level: number): string => {
  switch (level) {
    case 1.0:
      return 'success'
    case 0.8:
      return 'warning'
    case 0.5:
      return 'warning'
    case 0.2:
      return 'danger'
    case 0.0:
      return 'danger'
    default:
      return 'info'
  }
}

// 格式化日期
const formatDate = (dateStr: string | null): string => {
  if (!dateStr) return '-'
  const date = new Date(dateStr)
  return date.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}

// 格式化数字
const formatNumber = (num: number | null): string => {
  if (!num) return '0'
  if (num >= 10000) {
    return (num / 10000).toFixed(1) + 'w'
  }
  return num.toString()
}

// 获取当前登录用户ID（从 localStorage 获取）
const getCurrentOperatorId = (): number => {
  const userStr = localStorage.getItem('admin_user')
  if (userStr) {
    try {
      const user = JSON.parse(userStr)
      return user.id || 1
    } catch {
      return 1
    }
  }
  return 1
}

// 加载用户列表
const loadUsers = async () => {
  loading.value = true
  try {
    const params = new URLSearchParams()
    params.append('page', String(currentPage.value - 1))
    params.append('size', String(pageSize.value))
    if (searchForm.keyword) {
      params.append('keyword', searchForm.keyword)
    }
    if (searchForm.status !== null && searchForm.status !== undefined && searchForm.status !== '') {
      params.append('status', String(searchForm.status))
    }
    if (searchForm.rateLimitStatus) {
      params.append('rateLimitStatus', searchForm.rateLimitStatus)
    }

    const response = await fetch(`${USERS_API}?${params}`)
    const result = await response.json()

    if (result.content) {
      users.value = result.content || []
      total.value = result.totalElements || 0
    } else if (result.code === 200) {
      users.value = result.data?.content || []
      total.value = result.data?.totalElements || 0
    }
  } catch (error) {
    console.error('加载用户列表失败:', error)
    ElMessage.error('加载失败，请检查网络')
  } finally {
    loading.value = false
  }
}

// 加载统计数据
const loadStats = async () => {
  try {
    // 获取限流统计
    const rateLimitResponse = await fetch(`${RATE_LIMIT_API}/stats`)
    const rateLimitResult = await rateLimitResponse.json()

    // 获取用户总数
    const usersResponse = await fetch(`${USERS_API}?page=0&size=1`)
    const usersResult = await usersResponse.json()

    const activeRateLimits = rateLimitResult.data?.active || 0
    const totalUsers = usersResult.totalElements || 0
    const blockedUsers = rateLimitResult.data?.levelStats?.blocked || 0

    stats.value = {
      totalUsers,
      activeRateLimits,
      normalUsers: totalUsers - activeRateLimits,
      blockedUsers
    }
  } catch (error) {
    console.error('加载统计失败:', error)
  }
}

// 搜索
const handleSearch = () => {
  currentPage.value = 1
  loadUsers()
}

// 重置
const handleReset = () => {
  searchForm.keyword = ''
  searchForm.rateLimitStatus = null
  searchForm.status = null
  currentPage.value = 1
  loadUsers()
}

// 分页
const handlePageChange = (page: number) => {
  currentPage.value = page
  loadUsers()
}

const handleSizeChange = (size: number) => {
  pageSize.value = size
  currentPage.value = 1
  loadUsers()
}

// 打开设置限流对话框
const openSetRateLimitDialog = (row: User) => {
  formData.userId = row.id
  formData.username = row.username
  formData.nickname = row.nickname
  formData.avatar = row.avatar
  formData.rateLimitLevel = row.hasRateLimit ? row.rateLimitLevel : 1.0
  formData.reason = row.rateLimitReason || ''
  formData.endedAt = null
  dialogVisible.value = true
}

// 打开头像查看模态框
const showAvatarModal = (avatarUrl: string | null) => {
  currentAvatarUrl.value = avatarUrl
  if (!avatarUrl) {
    currentAvatarInitial.value = 'U'
  }
  avatarModalVisible.value = true
}

// 关闭头像查看模态框
const closeAvatarModal = () => {
  avatarModalVisible.value = false
  currentAvatarUrl.value = null
}

// 打开编辑用户对话框
const openEditDialog = (row: User) => {
  editFormData.id = row.id
  editFormData.username = row.username
  editFormData.nickname = row.nickname || ''
  editFormData.avatar = row.avatar || ''
  editFormData.currentAvatar = row.avatar || ''
  editFormData.signature = (row as any).signature || ''
  editFormData.gender = row.gender || 0
  editFormData.birthday = (row as any).birthday || ''
  editFormData.location = row.location || ''
  editFormData.showBirthday = (row as any).showBirthday ?? 1
  editFormData.backgroundCover = (row as any).backgroundCover || ''
  editDialogVisible.value = true
}

// 预览大头像
const previewLargeAvatar = () => {
  if (editFormData.avatar || editFormData.currentAvatar) {
    largeAvatarVisible.value = true
  }
}

// 头像上传前校验
const beforeAvatarUpload = (file: File) => {
  const isImage = file.type.startsWith('image/')
  const isLt5M = file.size / 1024 / 1024 < 5

  if (!isImage) {
    ElMessage.error('只能上传图片文件！')
    return false
  }
  if (!isLt5M) {
    ElMessage.error('头像图片大小不能超过 5MB！')
    return false
  }
  return true
}

// 处理头像上传
const handleAvatarUpload = async (options: any) => {
  const { file, onSuccess, onError } = options
  avatarUploading.value = true

  try {
    const formData = new FormData()
    formData.append('file', file)

    const response = await fetch(`${USERS_API}/${editFormData.id}/avatar/upload`, {
      method: 'POST',
      body: formData
    })

    const result = await response.json()

    if (result.code === 200) {
      editFormData.avatar = result.avatar
      editFormData.currentAvatar = result.avatar
      // 立即更新用户列表中对应用户的头像
      const userIndex = users.value.findIndex(u => u.id === editFormData.id)
      if (userIndex !== -1) {
        users.value[userIndex].avatar = result.avatar
      }
      ElMessage.success('头像上传成功')
      onSuccess(result)
    } else {
      ElMessage.error(result.message || '头像上传失败')
      onError(new Error(result.message))
    }
  } catch (error) {
    console.error('头像上传失败:', error)
    ElMessage.error('头像上传失败，请检查网络')
    onError(error)
  } finally {
    avatarUploading.value = false
  }
}

// 背景封面上传前校验
const beforeBackgroundUpload = (file: File) => {
  const isImage = file.type.startsWith('image/')
  const isLt10M = file.size / 1024 / 1024 < 10

  if (!isImage) {
    ElMessage.error('只能上传图片文件！')
    return false
  }
  if (!isLt10M) {
    ElMessage.error('背景图片大小不能超过 10MB！')
    return false
  }
  return true
}

// 处理背景封面上传
const handleBackgroundUpload = async (options: any) => {
  const { file, onSuccess, onError } = options
  backgroundUploading.value = true

  try {
    const formData = new FormData()
    formData.append('file', file)

    const response = await fetch(`${USERS_API}/${editFormData.id}/background/upload`, {
      method: 'POST',
      body: formData
    })

    const result = await response.json()

    if (result.code === 200) {
      editFormData.backgroundCover = result.backgroundCover
      ElMessage.success('背景封面上传成功')
      onSuccess(result)
    } else {
      ElMessage.error(result.message || '背景封面上传失败')
      onError(new Error(result.message))
    }
  } catch (error) {
    console.error('背景封面上传失败:', error)
    ElMessage.error('背景封面上传失败，请检查网络')
    onError(error)
  } finally {
    backgroundUploading.value = false
  }
}

// 提交编辑（不包含头像，头像通过单独接口上传）
const handleEditSubmit = async () => {
  if (!editFormRef.value) return

  await editFormRef.value.validate(async (valid) => {
    if (!valid) return

    editLoading.value = true
    try {
      // 头像单独上传，不在这里提交
      const response = await fetch(`${USERS_API}/${editFormData.id}`, {
        method: 'PUT',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({
          nickname: editFormData.nickname,
          signature: editFormData.signature,
          gender: editFormData.gender,
          birthday: editFormData.birthday,
          location: editFormData.location,
          showBirthday: editFormData.showBirthday,
          backgroundCover: editFormData.backgroundCover
        })
      })
      const result = await response.json()

      if (result.code === 200) {
        ElMessage.success('用户信息更新成功')
        editDialogVisible.value = false
        loadUsers()
      } else {
        ElMessage.error(result.message || '更新失败')
      }
    } catch (error) {
      console.error('更新用户信息失败:', error)
      ElMessage.error('更新失败，请检查网络')
    } finally {
      editLoading.value = false
    }
  })
}

// 提交限流设置
const handleSubmit = async () => {
  if (!formRef.value) return

  await formRef.value.validate(async (valid) => {
    if (!valid) return

    loading.value = true
    try {
      const params = new URLSearchParams()
      params.append('level', String(formData.rateLimitLevel))
      params.append('operatorId', String(getCurrentOperatorId()))
      if (formData.reason) {
        params.append('reason', formData.reason)
      }
      if (formData.endedAt) {
        // 转换为 ISO 格式字符串
        const date = new Date(formData.endedAt)
        const year = date.getFullYear()
        const month = String(date.getMonth() + 1).padStart(2, '0')
        const day = String(date.getDate()).padStart(2, '0')
        const hours = String(date.getHours()).padStart(2, '0')
        const minutes = String(date.getMinutes()).padStart(2, '0')
        const seconds = String(date.getSeconds()).padStart(2, '0')
        const isoDate = `${year}-${month}-${day}T${hours}:${minutes}:${seconds}`
        params.append('endedAt', isoDate)
      }

      const response = await fetch(`${RATE_LIMIT_API}/set/${formData.userId}?${params}`, {
        method: 'POST'
      })
      const result = await response.json()

      if (result.code === 200) {
        ElMessage.success('限流设置成功')
        dialogVisible.value = false
        loadUsers()
        loadStats()
      } else {
        ElMessage.error(result.message || '设置失败')
      }
    } catch (error) {
      console.error('设置限流失败:', error)
      ElMessage.error('设置失败，请检查网络')
    } finally {
      loading.value = false
    }
  })
}

// 解除限流
const handleRemove = async (row: User) => {
  try {
    await ElMessageBox.confirm(
      `确定要解除用户 ${row.nickname} 的限流吗？`,
      '提示',
      {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )

    loading.value = true
    const params = new URLSearchParams()
    params.append('operatorId', String(getCurrentOperatorId()))

    const response = await fetch(`${RATE_LIMIT_API}/remove/${row.id}?${params}`, {
      method: 'POST'
    })
    const result = await response.json()

    if (result.code === 200) {
      ElMessage.success('限流已解除')
      loadUsers()
      loadStats()
    } else {
      ElMessage.error(result.message || '解除失败')
    }
  } catch {
    // 用户取消
  } finally {
    loading.value = false
  }
}

// 封禁用户
const handleBan = async (row: User) => {
  try {
    await ElMessageBox.confirm(
      `确定要封禁用户 ${row.nickname} 吗？封禁后该用户将被禁止登录。`,
      '确认封禁',
      {
        confirmButtonText: '确定封禁',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )

    loading.value = true
    const params = new URLSearchParams()
    params.append('operatorId', String(getCurrentOperatorId()))
    params.append('action', 'ban')

    const response = await fetch(`${USERS_API}/${row.id}/status?${params}`, {
      method: 'POST'
    })
    const result = await response.json()

    if (result.code === 200) {
      ElMessage.success('用户已封禁')
      loadUsers()
      loadStats()
    } else {
      ElMessage.error(result.message || '封禁失败')
    }
  } catch {
    // 用户取消
  } finally {
    loading.value = false
  }
}

// 解禁用户
const handleUnban = async (row: User) => {
  try {
    await ElMessageBox.confirm(
      `确定要解禁用户 ${row.username} 吗？解禁后该用户将恢复正常状态。`,
      '确认解禁',
      {
        confirmButtonText: '确定解禁',
        cancelButtonText: '取消',
        type: 'success'
      }
    )

    loading.value = true
    const params = new URLSearchParams()
    params.append('operatorId', String(getCurrentOperatorId()))
    params.append('action', 'unban')

    const response = await fetch(`${USERS_API}/${row.id}/status?${params}`, {
      method: 'POST'
    })
    const result = await response.json()

    if (result.code === 200) {
      ElMessage.success('用户已解禁')
      loadUsers()
      loadStats()
    } else {
      ElMessage.error(result.message || '解禁失败')
    }
  } catch {
    // 用户取消
  } finally {
    loading.value = false
  }
}

// 初始化
onMounted(() => {
  loadUsers()
  loadStats()
})
</script>

<style scoped>
.rate-limit-container {
  padding: 20px;
  overflow-x: hidden;
  height: calc(100vh - 70px);
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
}

/* 统计卡片 */
.stats-row {
  flex-shrink: 0;
  margin-bottom: 15px;
  overflow: hidden;
}

.stats-row > .el-col {
  height: 100px;
  overflow: hidden;
}

.stats-row > .el-col > .el-card {
  height: 100%;
  overflow: hidden;
}

/* 搜索栏 */
.search-card {
  flex-shrink: 0;
  margin-bottom: 15px;
  overflow: hidden;
}

.stat-card {
  border-radius: 8px;
}

.stat-card :deep(.el-card__body) {
  padding: 20px;
}

.stat-content {
  display: flex;
  align-items: center;
  gap: 16px;
}

.stat-icon {
  width: 48px;
  height: 48px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
}

.stat-total .stat-icon {
  background: linear-gradient(135deg, #409eff, #3498db);
  color: white;
}

.stat-active .stat-icon {
  background: linear-gradient(135deg, #f56c6c, #e74c3c);
  color: white;
}

.stat-normal .stat-icon {
  background: linear-gradient(135deg, #67c23a, #2ecc71);
  color: white;
}

.stat-blocked .stat-icon {
  background: linear-gradient(135deg, #909399, #7f8c8d);
  color: white;
}

.stat-info {
  flex: 1;
}

.stat-value {
  font-size: 28px;
  font-weight: 600;
  color: #303133;
  line-height: 1.2;
}

.stat-label {
  font-size: 14px;
  color: #909399;
  margin-top: 4px;
}

/* 搜索栏 */
.search-card {
  margin-bottom: 15px;
  overflow: hidden;
}

.search-form {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  overflow: hidden;
}

/* 表格卡片 */
.table-card {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  min-height: 0;
}

.table-card :deep(.el-card__body) {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 0;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-shrink: 0;
  height: 40px;
}

.table-wrapper {
  overflow: auto;
  flex: 1;
  min-height: 0;
}

.text-gray {
  color: #909399;
}

/* 用户信息展示 */
.user-info-display {
  display: flex;
  align-items: center;
  gap: 12px;
}

.user-info-text {
  display: flex;
  flex-direction: column;
}

.username {
  font-weight: 500;
  color: #303133;
}

.nickname {
  font-size: 12px;
  color: #909399;
}

/* 编辑用户对话框 */
.edit-user-header {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px;
  background: #f5f7fa;
  border-radius: 8px;
  margin-bottom: 16px;
}

.edit-avatar {
  border: 2px solid #fff;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.1);
}

.edit-user-info {
  display: flex;
  flex-direction: column;
}

.edit-username {
  font-size: 18px;
  font-weight: 600;
  color: #303133;
}

.edit-userid {
  font-size: 13px;
  color: #909399;
  margin-top: 4px;
}

.no-avatar-tip {
  text-align: center;
  color: #909399;
  padding: 40px;
}

/* 头像上传组件 */
.avatar-upload-wrapper {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}

.avatar-uploader {
  width: 100px;
  height: 100px;
  border: 1px dashed #d9d9d9;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: border-color 0.3s;
  overflow: hidden;
}

.avatar-uploader:hover {
  border-color: #409eff;
}

.avatar-preview-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.avatar-uploader-icon {
  font-size: 28px;
  color: #8c939d;
}

.avatar-upload-tip {
  display: flex;
  flex-direction: column;
  gap: 4px;
  color: #606266;
  font-size: 13px;
}

.tip-text {
  color: #909399;
  font-size: 12px;
}

/* 背景封面上传组件 */
.background-upload-wrapper {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.background-uploader {
  width: 100%;
  height: 120px;
  border: 1px dashed #d9d9d9;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: border-color 0.3s;
  overflow: hidden;
  background: #fafafa;
}

.background-uploader:hover {
  border-color: #409eff;
}

.background-preview-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.background-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  color: #909399;
  font-size: 13px;
}

.background-placeholder .el-icon {
  font-size: 28px;
}

.background-upload-tip {
  color: #909399;
  font-size: 12px;
}

.avatar-preview-large {
  max-width: 100%;
  max-height: 60vh;
  border-radius: 8px;
  object-fit: contain;
}

/* 限流等级说明 */
.level-description {
  padding: 10px;
  background: #f5f7fa;
  border-radius: 4px;
  font-size: 13px;
}

.level-description p {
  margin: 5px 0;
  display: flex;
  align-items: center;
  gap: 8px;
}

.clickable-avatar {
  cursor: pointer;
  transition: transform 0.2s;
}

.clickable-avatar:hover {
  transform: scale(1.1);
}

.avatar-viewer {
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 20px;
}

.avatar-preview {
  max-width: 100%;
  max-height: 60vh;
  border-radius: 8px;
  object-fit: contain;
}

.avatar-placeholder {
  display: flex;
  justify-content: center;
  align-items: center;
}

/* 分页 */
.pagination-wrapper {
  flex-shrink: 0;
  padding: 10px 20px;
  border-top: 1px solid #e4e7ed;
  background: white;
  margin-top: auto;
  height: 52px;
  display: flex;
  align-items: center;
}

/* 响应式 */
@media (max-width: 750px) {
  .stats-row .el-col {
    margin-bottom: 10px;
  }
}
</style>
