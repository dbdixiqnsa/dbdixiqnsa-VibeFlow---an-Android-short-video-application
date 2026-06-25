<template>
  <div class="dashboard-container">
    <!-- 页面标题 -->
    <div class="page-header">
      <h1 class="page-title">数据仪表板</h1>
      <p class="page-subtitle">实时监控系统运行状态和数据统计</p>
    </div>

    <!-- 错误提示 -->
    <a-alert
      v-if="error"
      :message="error"
      type="error"
      show-icon
      closable
      class="mb-4"
    >
      <template #action>
        <a-button size="small" @click="loadAllData" type="primary" danger>
          重试
        </a-button>
      </template>
    </a-alert>

    <!-- 加载状态 -->
    <div v-if="loading" class="loading-container">
      <a-spin size="large" />
      <p class="mt-4 text-gray-600">正在加载数据...</p>
    </div>

    <!-- 主要内容 -->
    <div v-else class="content-container">
      <!-- 第一行：核心指标卡片 -->
      <div class="section">
        <h2 class="section-title">
          <span class="title-icon bg-blue-500"></span>
          核心数据概览
        </h2>
        <a-row :gutter="[16, 16]">
          <!-- 用户统计 -->
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="stat-card stat-card-blue">
              <div class="stat-icon">
                <UserOutlined />
              </div>
              <div class="stat-content">
                <div class="stat-label">总用户数</div>
                <div class="stat-value">{{ formatNumber(stats.totalUsers) }}</div>
                <div class="stat-trend">
                  <span class="trend-up">+{{ stats.todayRegisteredUsers }}</span>
                  今日新增
                </div>
              </div>
            </div>
          </a-col>

          <!-- 视频统计 -->
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="stat-card stat-card-red">
              <div class="stat-icon">
                <VideoCameraOutlined />
              </div>
              <div class="stat-content">
                <div class="stat-label">总视频数</div>
                <div class="stat-value">{{ formatNumber(stats.totalVideos) }}</div>
                <div class="stat-trend">
                  <span class="trend-up">+{{ stats.todayUploadedVideos }}</span>
                  今日上传
                </div>
              </div>
            </div>
          </a-col>

          <!-- 商家/店铺统计 -->
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="stat-card stat-card-orange">
              <div class="stat-icon">
                <ShopOutlined />
              </div>
              <div class="stat-content">
                <div class="stat-label">店铺总数</div>
                <div class="stat-value">{{ formatNumber(stats.totalStores) }}</div>
                <div class="stat-trend">
                  <span class="trend-green">{{ stats.activeStores }}</span>
                  营业中
                </div>
              </div>
            </div>
          </a-col>

          <!-- 商品统计 -->
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="stat-card stat-card-green">
              <div class="stat-icon">
                <ShoppingOutlined />
              </div>
              <div class="stat-content">
                <div class="stat-label">商品总数</div>
                <div class="stat-value">{{ formatNumber(stats.totalProducts) }}</div>
                <div class="stat-trend">
                  <span class="trend-green">{{ stats.activeProducts }}</span>
                  在售中
                </div>
              </div>
            </div>
          </a-col>

          <!-- 订单统计 -->
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="stat-card stat-card-purple">
              <div class="stat-icon">
                <ShoppingCartOutlined />
              </div>
              <div class="stat-content">
                <div class="stat-label">订单总数</div>
                <div class="stat-value">{{ formatNumber(stats.totalOrders) }}</div>
                <div class="stat-trend">
                  <span class="trend-up">+{{ stats.todayOrders }}</span>
                  今日订单
                </div>
              </div>
            </div>
          </a-col>

          <!-- 直播统计 -->
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="stat-card stat-card-cyan">
              <div class="stat-icon">
                <PlayCircleOutlined />
              </div>
              <div class="stat-content">
                <div class="stat-label">直播房间</div>
                <div class="stat-value">{{ formatNumber(stats.totalLiveRooms) }}</div>
                <div class="stat-trend">
                  <span class="trend-green">{{ stats.activeLiveRooms }}</span>
                  正在直播
                </div>
              </div>
            </div>
          </a-col>
        </a-row>
      </div>

      <!-- 第二行：待处理事项 -->
      <div class="section">
        <h2 class="section-title">
          <span class="title-icon bg-orange-500"></span>
          待处理事项
        </h2>
        <a-row :gutter="[16, 16]">
          <a-col :xs="12" :sm="8" :lg="6">
            <div class="pending-card pending-card-yellow">
              <div class="pending-icon">
                <FileSearchOutlined />
              </div>
              <div class="pending-info">
                <div class="pending-value">{{ stats.pendingVideos }}</div>
                <div class="pending-label">待审核视频</div>
              </div>
            </div>
          </a-col>
          <a-col :xs="12" :sm="8" :lg="6">
            <div class="pending-card pending-card-blue">
              <div class="pending-icon">
                <SolutionOutlined />
              </div>
              <div class="pending-info">
                <div class="pending-value">{{ stats.pendingApplications }}</div>
                <div class="pending-label">待审核申请</div>
              </div>
            </div>
          </a-col>
          <a-col :xs="12" :sm="8" :lg="6">
            <div class="pending-card pending-card-red">
              <div class="pending-icon">
                <WarningOutlined />
              </div>
              <div class="pending-info">
                <div class="pending-value">{{ stats.pendingReports }}</div>
                <div class="pending-label">待处理举报</div>
              </div>
            </div>
          </a-col>
          <a-col :xs="12" :sm="8" :lg="6">
            <div class="pending-card pending-card-green">
              <div class="pending-icon">
                <ContainerOutlined />
              </div>
              <div class="pending-info">
                <div class="pending-value">{{ stats.pendingOrders }}</div>
                <div class="pending-label">待发货订单</div>
              </div>
            </div>
          </a-col>
        </a-row>
      </div>

      <!-- 第三行：图表区域 -->
      <div class="section">
        <h2 class="section-title">
          <span class="title-icon bg-indigo-500"></span>
          数据趋势分析
        </h2>
        <a-row :gutter="[16, 16]">
          <!-- 用户增长趋势 -->
          <a-col :xs="24" :lg="12">
            <div class="chart-card">
              <div class="chart-header">
                <span class="chart-title">用户增长趋势</span>
                <span class="chart-subtitle">最近30天</span>
              </div>
              <v-chart class="chart" :option="userChartOption" autoresize />
            </div>
          </a-col>

          <!-- 视频上传趋势 -->
          <a-col :xs="24" :lg="12">
            <div class="chart-card">
              <div class="chart-header">
                <span class="chart-title">视频上传趋势</span>
                <span class="chart-subtitle">最近30天</span>
              </div>
              <v-chart class="chart" :option="videoChartOption" autoresize />
            </div>
          </a-col>

          <!-- 互动数据趋势 -->
          <a-col :xs="24" :lg="12">
            <div class="chart-card">
              <div class="chart-header">
                <span class="chart-title">用户互动趋势</span>
                <span class="chart-subtitle">最近30天</span>
              </div>
              <v-chart class="chart" :option="interactionChartOption" autoresize />
            </div>
          </a-col>

          <!-- 订单趋势 -->
          <a-col :xs="24" :lg="12">
            <div class="chart-card">
              <div class="chart-header">
                <span class="chart-title">订单趋势</span>
                <span class="chart-subtitle">最近30天</span>
              </div>
              <v-chart class="chart" :option="orderChartOption" autoresize />
            </div>
          </a-col>
        </a-row>
      </div>

      <!-- 第四行：分布图表 -->
      <div class="section">
        <h2 class="section-title">
          <span class="title-icon bg-pink-500"></span>
          数据分布分析
        </h2>
        <a-row :gutter="[16, 16]">
          <!-- 视频审核状态分布 -->
          <a-col :xs="24" :sm="12" :lg="8">
            <div class="chart-card">
              <div class="chart-header">
                <span class="chart-title">视频审核状态</span>
              </div>
              <v-chart class="chart" :option="videoAuditPieOption" autoresize />
            </div>
          </a-col>

          <!-- 订单状态分布 -->
          <a-col :xs="24" :sm="12" :lg="8">
            <div class="chart-card">
              <div class="chart-header">
                <span class="chart-title">订单状态分布</span>
              </div>
              <v-chart class="chart" :option="orderPieOption" autoresize />
            </div>
          </a-col>

          <!-- 商家申请状态 -->
          <a-col :xs="24" :sm="12" :lg="8">
            <div class="chart-card">
              <div class="chart-header">
                <span class="chart-title">商家申请状态</span>
              </div>
              <v-chart class="chart" :option="applicationPieOption" autoresize />
            </div>
          </a-col>
        </a-row>
      </div>

      <!-- 第五行：系统健康监控（真实指标 + 定时刷新） -->
      <div class="section">
        <div class="health-section-head">
          <h2 class="section-title health-title">
            <span class="title-icon bg-teal-500"></span>
            系统健康监控
          </h2>
          <div class="health-meta">
            <span class="health-pulse" :class="{ active: healthPolling }" />
            <span class="text-gray-500 text-sm">每 {{ HEALTH_POLL_INTERVAL_MS / 1000 }} 秒刷新</span>
            <span v-if="systemStatus.lastHealthCheck" class="text-gray-400 text-sm ml-2">
              最近检测：{{ systemStatus.lastHealthCheck }}
            </span>
          </div>
        </div>
        <a-row :gutter="[16, 16]">
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="system-card">
              <div class="system-icon">
                <DatabaseOutlined />
              </div>
              <div class="system-info">
                <div class="system-label">数据库</div>
                <div
                  class="system-status"
                  :class="dbStatusClass"
                >{{ dbStatusText }}</div>
                <div v-if="systemStatus.databaseMessage" class="system-hint">{{ systemStatus.databaseMessage }}</div>
              </div>
            </div>
          </a-col>
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="system-card">
              <div class="system-icon">
                <CloudServerOutlined />
              </div>
              <div class="system-info">
                <div class="system-label">网络吞吐</div>
                <div class="system-value system-value-network">
                  <template v-if="systemStatus.networkReady">
                    <div class="net-line">↓ {{ formatNetKbps(systemStatus.networkRecvBps) }}</div>
                    <div class="net-line">↑ {{ formatNetKbps(systemStatus.networkSentBps) }}</div>
                  </template>
                  <span v-else class="system-hint">首次采样后显示…</span>
                </div>
              </div>
            </div>
          </a-col>
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="system-card">
              <div class="system-icon">
                <DashboardOutlined />
              </div>
              <div class="system-info">
                <div class="system-label">CPU（系统）</div>
                <div class="system-value">{{ (systemStatus.cpuUsage * 100).toFixed(1) }}%</div>
              </div>
            </div>
          </a-col>
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="system-card">
              <div class="system-icon">
                <BarChartOutlined />
              </div>
              <div class="system-info">
                <div class="system-label">物理内存</div>
                <div class="system-value">{{ (systemStatus.memoryUsage * 100).toFixed(1) }}%</div>
              </div>
            </div>
          </a-col>
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="system-card">
              <div class="system-icon">
                <HddOutlined />
              </div>
              <div class="system-info">
                <div class="system-label">磁盘（{{ diskPathShort }}）</div>
                <div class="system-value">{{ (systemStatus.diskUsage * 100).toFixed(1) }}%</div>
              </div>
            </div>
          </a-col>
          <a-col :xs="12" :sm="8" :lg="4">
            <div class="system-card">
              <div class="system-icon">
                <ApiOutlined />
              </div>
              <div class="system-info">
                <div class="system-label">JVM 堆</div>
                <div class="system-value">{{ (jvmHeapPct * 100).toFixed(1) }}%</div>
                <div v-if="systemStatus.jvmHeapUsedMb != null" class="system-hint">
                  {{ systemStatus.jvmHeapUsedMb }} MB
                  <template v-if="systemStatus.jvmHeapMaxMb"> / {{ systemStatus.jvmHeapMaxMb }} MB</template>
                </div>
              </div>
            </div>
          </a-col>
        </a-row>
        <div class="health-chart-wrap">
          <div class="chart-header">
            <span class="chart-title">资源使用率趋势</span>
            <span class="chart-subtitle">最近采样（实时累加，最多 {{ HEALTH_MAX_POINTS }} 点）</span>
          </div>
          <v-chart class="chart health-chart" :option="healthTrendOption" autoresize />
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { LineChart, BarChart, PieChart } from 'echarts/charts'
import {
  TitleComponent,
  TooltipComponent,
  LegendComponent,
  GridComponent
} from 'echarts/components'
import VChart from 'vue-echarts'
import {
  UserOutlined,
  VideoCameraOutlined,
  ShopOutlined,
  ShoppingOutlined,
  ShoppingCartOutlined,
  PlayCircleOutlined,
  FileSearchOutlined,
  SolutionOutlined,
  WarningOutlined,
  ContainerOutlined,
  DatabaseOutlined,
  CloudServerOutlined,
  DashboardOutlined,
  BarChartOutlined,
  HddOutlined,
  ApiOutlined
} from '@ant-design/icons-vue'
import {
  getDashboardStats,
  getUserStats,
  getVideoStats,
  getInteractionStats,
  getOrderStats,
  getStoreStats,
  getSystemStatus,
  type DashboardStats,
  type UserStats,
  type VideoStats,
  type InteractionStats,
  type OrderStats,
  type StoreStats,
  type SystemStatus
} from '@/api/dashboard'

// 注册ECharts组件
use([
  CanvasRenderer,
  LineChart,
  BarChart,
  PieChart,
  TitleComponent,
  TooltipComponent,
  LegendComponent,
  GridComponent
])

// 数据状态
const loading = ref(true)
const error = ref<string | null>(null)

// 核心数据
const stats = ref<DashboardStats>({
  totalUsers: 0,
  todayRegisteredUsers: 0,
  activeUsers: 0,
  userGrowthRate: 0,
  totalVideos: 0,
  todayUploadedVideos: 0,
  pendingVideos: 0,
  approvedVideos: 0,
  rejectedVideos: 0,
  totalStores: 0,
  activeStores: 0,
  pendingApplications: 0,
  approvedApplications: 0,
  rejectedApplications: 0,
  totalProducts: 0,
  activeProducts: 0,
  todayProducts: 0,
  totalOrders: 0,
  todayOrders: 0,
  pendingOrders: 0,
  completedOrders: 0,
  totalLiveRooms: 0,
  activeLiveRooms: 0,
  totalViewers: 0,
  pendingReports: 0,
  todayReports: 0,
  handledReports: 0,
  todayLikes: 0,
  todayComments: 0,
  totalComments: 0,
  totalCategories: 0,
  totalAdminUsers: 0,
  activeAdminUsers: 0
})

// 图表数据
const userStats = ref<UserStats>({
  userTrend: [],
  genderDistribution: [],
  monthlyRegistration: []
})

const videoStats = ref<VideoStats>({
  videoTrend: [],
  auditDistribution: [],
  popularityDistribution: [],
  qualityDistribution: []
})

const interactionStats = ref<InteractionStats>({
  interactionTrend: [],
  interactionTypeDistribution: []
})

const orderStats = ref<OrderStats>({
  orderTrend: [],
  statusDistribution: []
})

const storeStats = ref<StoreStats>({
  storeTrend: [],
  statusDistribution: [],
  applicationStatusDistribution: []
})

const systemStatus = ref<SystemStatus>({
  databaseStatus: 'UNKNOWN',
  lastHealthCheck: '',
  cacheStatus: 'UNKNOWN',
  cacheHitRate: 0,
  cpuUsage: 0,
  memoryUsage: 0,
  diskUsage: 0
})

// 系统健康轮询与折线图配置
const HEALTH_POLL_INTERVAL_MS = 1000
const HEALTH_MAX_POINTS = 120

const healthPolling = ref(false)
const healthLoading = ref(false)
let lastHealthErrorAt = 0
const healthLabels = ref<string[]>([])
const cpuSeries = ref<number[]>([])
const memSeries = ref<number[]>([])
const diskSeries = ref<number[]>([])
const jvmSeries = ref<number[]>([])
/** 总吞吐 KB/s，独立 Y 轴，与 CPU 曲线含义不同 */
const networkKbpsSeries = ref<number[]>([])

let healthTimer: number | null = null

// 工具函数
const formatNumber = (num: number): string => {
  if (num >= 1000000) {
    return (num / 1000000).toFixed(1) + 'M'
  } else if (num >= 1000) {
    return (num / 1000).toFixed(1) + 'K'
  }
  return num.toString()
}

const clampPercent = (value: number | undefined | null): number => {
  if (value == null || Number.isNaN(value)) return 0
  if (value < 0) return 0
  if (value > 1) return 1
  return value
}

// 系统状态展示文案与样式
const dbStatusText = computed(() => {
  switch (systemStatus.value.databaseStatus) {
    case 'CONNECTED':
      return '已连接'
    case 'UNHEALTHY':
      return '异常'
    case 'DISCONNECTED':
      return '不可用'
    default:
      return systemStatus.value.databaseStatus || '未知'
  }
})

const dbStatusClass = computed(() => {
  const status = systemStatus.value.databaseStatus
  if (status === 'CONNECTED') return 'success'
  if (status === 'UNHEALTHY') return 'warning'
  if (status === 'DISCONNECTED') return 'danger'
  return 'unknown'
})

const cacheStatusText = computed(() => {
  if (systemStatus.value.cacheStatus === 'NOT_CONFIGURED') return '未配置'
  return systemStatus.value.cacheStatus || '未知'
})

const cacheStatusClass = computed(() => {
  const status = systemStatus.value.cacheStatus
  if (status === 'NOT_CONFIGURED') return 'unknown'
  if (status === 'HEALTHY') return 'success'
  return 'warning'
})

const jvmHeapPct = computed(() =>
  clampPercent(systemStatus.value.jvmHeapUsage ?? 0)
)

const diskPathShort = computed(() => {
  const path = systemStatus.value.diskPath || ''
  if (!path) return ''
  if (path.length <= 8) return path
  return path.slice(0, 8)
})

/** 字节/秒 → 可读字符串（KB/s 或 MB/s） */
const formatNetKbps = (bps: number | undefined | null): string => {
  if (bps == null || Number.isNaN(bps) || bps < 0) return '0 KB/s'
  const kb = bps / 1024
  if (kb >= 1024) return `${(kb / 1024).toFixed(2)} MB/s`
  return `${kb.toFixed(1)} KB/s`
}

const pushHealthPoint = (s: SystemStatus) => {
  const label =
    (s.lastHealthCheck && s.lastHealthCheck.slice(11, 19)) ||
    new Date().toLocaleTimeString()

  healthLabels.value.push(label)
  cpuSeries.value.push(parseFloat((clampPercent(s.cpuUsage) * 100).toFixed(1)))
  memSeries.value.push(
    parseFloat((clampPercent(s.memoryUsage) * 100).toFixed(1))
  )
  diskSeries.value.push(
    parseFloat((clampPercent(s.diskUsage) * 100).toFixed(1))
  )
  jvmSeries.value.push(
    parseFloat((clampPercent(s.jvmHeapUsage ?? 0) * 100).toFixed(1))
  )
  const totalBps = s.networkTotalBps ?? 0
  networkKbpsSeries.value.push(
    parseFloat(((totalBps > 0 ? totalBps : 0) / 1024).toFixed(2))
  )

  const trim = (arr: unknown[]) => {
    if (arr.length > HEALTH_MAX_POINTS) {
      arr.splice(0, arr.length - HEALTH_MAX_POINTS)
    }
  }

  trim(healthLabels.value)
  trim(cpuSeries.value)
  trim(memSeries.value)
  trim(diskSeries.value)
  trim(jvmSeries.value)
  trim(networkKbpsSeries.value)
}

const fetchAndUpdateHealth = async () => {
  // 避免上一轮请求还没返回就再次发起，造成堆积和超时
  if (healthLoading.value) return
  healthLoading.value = true
  try {
    const data = await getSystemStatus()
    systemStatus.value = data
    pushHealthPoint(data)
  } catch (e: any) {
    const msg = e?.message ?? ''
    const code = e?.code
    const isTimeout =
      code === 'ECONNABORTED' || (typeof msg === 'string' && msg.includes('timeout'))
    const now = Date.now()
    // 仅在非超时，或距离上次日志超过 30 秒时再输出，避免刷屏
    if (!isTimeout || now - lastHealthErrorAt > 30_000) {
      // 保持静默为主，只做节流后的告警
      // eslint-disable-next-line no-console
      console.warn('获取系统健康状态失败', e)
      lastHealthErrorAt = now
    }
  } finally {
    healthLoading.value = false
  }
}

const startHealthPolling = () => {
  if (healthTimer != null) return
  healthPolling.value = true
  // 立即拉一次
  fetchAndUpdateHealth()
  healthTimer = window.setInterval(fetchAndUpdateHealth, HEALTH_POLL_INTERVAL_MS)
}

const stopHealthPolling = () => {
  healthPolling.value = false
  if (healthTimer != null) {
    window.clearInterval(healthTimer)
    healthTimer = null
  }
}

// 加载所有数据
const loadAllData = async () => {
  try {
    loading.value = true
    error.value = null

    const [
      dashboardData,
      userData,
      videoData,
      interactionData,
      orderData,
      storeData,
      systemData
    ] = await Promise.all([
      getDashboardStats(),
      getUserStats(),
      getVideoStats(),
      getInteractionStats(),
      getOrderStats(),
      getStoreStats(),
      getSystemStatus()
    ])

    stats.value = dashboardData
    userStats.value = userData
    videoStats.value = videoData
    interactionStats.value = interactionData
    orderStats.value = orderData
    storeStats.value = storeData
    systemStatus.value = systemData
    pushHealthPoint(systemData)

  } catch (err: any) {
    console.error('加载数据失败:', err)
    error.value = err.message || '数据加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

// 系统健康折线图：左轴 %（CPU/内存/磁盘/JVM），右轴 KB/s（网络总吞吐，与 CPU 无关）
const healthTrendOption = computed(() => ({
  tooltip: {
    trigger: 'axis'
  },
  legend: {
    data: ['CPU', '物理内存', '磁盘', 'JVM 堆', '网络总吞吐'],
    bottom: 0,
    textStyle: { color: '#666' }
  },
  grid: {
    left: '3%',
    right: '48px',
    bottom: '18%',
    containLabel: true
  },
  xAxis: {
    type: 'category',
    boundaryGap: false,
    data: healthLabels.value,
    axisLine: { lineStyle: { color: '#e0e0e0' } },
    axisLabel: { color: '#666' }
  },
  yAxis: [
    {
      type: 'value',
      name: '%',
      position: 'left',
      axisLabel: {
        color: '#666',
        formatter: '{value}%'
      },
      splitLine: { lineStyle: { type: 'dashed', color: '#eee' } }
    },
    {
      type: 'value',
      name: 'KB/s',
      position: 'right',
      axisLabel: {
        color: '#06b6d4',
        formatter: '{value}'
      },
      splitLine: { show: false }
    }
  ],
  series: [
    {
      name: 'CPU',
      type: 'line',
      yAxisIndex: 0,
      smooth: true,
      showSymbol: false,
      lineStyle: { color: '#3b82f6' },
      data: cpuSeries.value
    },
    {
      name: '物理内存',
      type: 'line',
      yAxisIndex: 0,
      smooth: true,
      showSymbol: false,
      lineStyle: { color: '#10b981' },
      data: memSeries.value
    },
    {
      name: '磁盘',
      type: 'line',
      yAxisIndex: 0,
      smooth: true,
      showSymbol: false,
      lineStyle: { color: '#8b5cf6' },
      data: diskSeries.value
    },
    {
      name: 'JVM 堆',
      type: 'line',
      yAxisIndex: 0,
      smooth: true,
      showSymbol: false,
      lineStyle: { color: '#f97316' },
      data: jvmSeries.value
    },
    {
      name: '网络总吞吐',
      type: 'line',
      yAxisIndex: 1,
      smooth: true,
      showSymbol: false,
      lineStyle: { color: '#06b6d4', width: 2 },
      areaStyle: { color: 'rgba(6, 182, 212, 0.08)' },
      data: networkKbpsSeries.value
    }
  ]
}))

// 用户增长趋势图
const userChartOption = computed(() => ({
  tooltip: {
    trigger: 'axis',
    axisPointer: { type: 'cross' }
  },
  grid: {
    left: '3%',
    right: '4%',
    bottom: '3%',
    containLabel: true
  },
  xAxis: {
    type: 'category',
    boundaryGap: false,
    data: userStats.value.userTrend.map(item => item.date.slice(5)),
    axisLine: { lineStyle: { color: '#e0e0e0' } },
    axisLabel: { color: '#666' }
  },
  yAxis: {
    type: 'value',
    axisLine: { show: false },
    axisLabel: { color: '#666' },
    splitLine: { lineStyle: { type: 'dashed', color: '#eee' } }
  },
  series: [{
    name: '新增用户',
    type: 'line',
    smooth: true,
    areaStyle: {
      color: {
        type: 'linear',
        x: 0, y: 0, x2: 0, y2: 1,
        colorStops: [
          { offset: 0, color: 'rgba(59, 130, 246, 0.3)' },
          { offset: 1, color: 'rgba(59, 130, 246, 0.05)' }
        ]
      }
    },
    lineStyle: { color: '#3b82f6', width: 2 },
    itemStyle: { color: '#3b82f6' },
    data: userStats.value.userTrend.map(item => item.count)
  }]
}))

// 视频上传趋势图
const videoChartOption = computed(() => ({
  tooltip: {
    trigger: 'axis',
    axisPointer: { type: 'shadow' }
  },
  grid: {
    left: '3%',
    right: '4%',
    bottom: '3%',
    containLabel: true
  },
  xAxis: {
    type: 'category',
    data: videoStats.value.videoTrend.map(item => item.date.slice(5)),
    axisLine: { lineStyle: { color: '#e0e0e0' } },
    axisLabel: { color: '#666' }
  },
  yAxis: {
    type: 'value',
    axisLine: { show: false },
    axisLabel: { color: '#666' },
    splitLine: { lineStyle: { type: 'dashed', color: '#eee' } }
  },
  series: [{
    name: '上传视频',
    type: 'bar',
    barWidth: '60%',
    itemStyle: {
      color: {
        type: 'linear',
        x: 0, y: 0, x2: 0, y2: 1,
        colorStops: [
          { offset: 0, color: '#ef4444' },
          { offset: 1, color: '#f87171' }
        ]
      },
      borderRadius: [4, 4, 0, 0]
    },
    data: videoStats.value.videoTrend.map(item => item.count)
  }]
}))

// 互动趋势图
const interactionChartOption = computed(() => ({
  tooltip: {
    trigger: 'axis',
    axisPointer: { type: 'cross' }
  },
  legend: {
    data: ['点赞', '评论', '分享'],
    bottom: 0,
    textStyle: { color: '#666' }
  },
  grid: {
    left: '3%',
    right: '4%',
    bottom: '15%',
    containLabel: true
  },
  xAxis: {
    type: 'category',
    data: interactionStats.value.interactionTrend.map(item => item.date.slice(5)),
    axisLine: { lineStyle: { color: '#e0e0e0' } },
    axisLabel: { color: '#666' }
  },
  yAxis: {
    type: 'value',
    axisLine: { show: false },
    axisLabel: { color: '#666' },
    splitLine: { lineStyle: { type: 'dashed', color: '#eee' } }
  },
  series: [
    {
      name: '点赞',
      type: 'line',
      smooth: true,
      lineStyle: { color: '#ec4899' },
      itemStyle: { color: '#ec4899' },
      data: interactionStats.value.interactionTrend.map(item => item.likes)
    },
    {
      name: '评论',
      type: 'line',
      smooth: true,
      lineStyle: { color: '#3b82f6' },
      itemStyle: { color: '#3b82f6' },
      data: interactionStats.value.interactionTrend.map(item => item.comments)
    },
    {
      name: '分享',
      type: 'line',
      smooth: true,
      lineStyle: { color: '#22c55e' },
      itemStyle: { color: '#22c55e' },
      data: interactionStats.value.interactionTrend.map(item => item.shares)
    }
  ]
}))

// 订单趋势图
const orderChartOption = computed(() => ({
  tooltip: {
    trigger: 'axis',
    axisPointer: { type: 'shadow' }
  },
  grid: {
    left: '3%',
    right: '4%',
    bottom: '3%',
    containLabel: true
  },
  xAxis: {
    type: 'category',
    data: orderStats.value.orderTrend.map(item => item.date.slice(5)),
    axisLine: { lineStyle: { color: '#e0e0e0' } },
    axisLabel: { color: '#666' }
  },
  yAxis: {
    type: 'value',
    axisLine: { show: false },
    axisLabel: { color: '#666' },
    splitLine: { lineStyle: { type: 'dashed', color: '#eee' } }
  },
  series: [{
    name: '订单数',
    type: 'line',
    smooth: true,
    areaStyle: {
      color: {
        type: 'linear',
        x: 0, y: 0, x2: 0, y2: 1,
        colorStops: [
          { offset: 0, color: 'rgba(139, 92, 246, 0.3)' },
          { offset: 1, color: 'rgba(139, 92, 246, 0.05)' }
        ]
      }
    },
    lineStyle: { color: '#8b5cf6', width: 2 },
    itemStyle: { color: '#8b5cf6' },
    data: orderStats.value.orderTrend.map(item => item.count)
  }]
}))

// 视频审核状态饼图
const videoAuditPieOption = computed(() => ({
  tooltip: {
    trigger: 'item',
    formatter: '{b}: {c} ({d}%)'
  },
  legend: {
    orient: 'vertical',
    right: 10,
    top: 'center',
    textStyle: { color: '#666' }
  },
  series: [{
    type: 'pie',
    radius: ['40%', '70%'],
    center: ['40%', '50%'],
    avoidLabelOverlap: false,
    itemStyle: {
      borderRadius: 8,
      borderColor: '#fff',
      borderWidth: 2
    },
    label: {
      show: false,
      position: 'center'
    },
    emphasis: {
      label: {
        show: true,
        fontSize: 16,
        fontWeight: 'bold'
      }
    },
    labelLine: { show: false },
    data: videoStats.value.auditDistribution.map((item, index) => ({
      name: item.status,
      value: item.count,
      itemStyle: {
        color: ['#fbbf24', '#3b82f6', '#22c55e', '#ef4444'][index]
      }
    }))
  }]
}))

// 订单状态饼图
const orderPieOption = computed(() => ({
  tooltip: {
    trigger: 'item',
    formatter: '{b}: {c} ({d}%)'
  },
  legend: {
    orient: 'vertical',
    right: 10,
    top: 'center',
    textStyle: { color: '#666' }
  },
  series: [{
    type: 'pie',
    radius: ['40%', '70%'],
    center: ['40%', '50%'],
    avoidLabelOverlap: false,
    itemStyle: {
      borderRadius: 8,
      borderColor: '#fff',
      borderWidth: 2
    },
    label: {
      show: false,
      position: 'center'
    },
    emphasis: {
      label: {
        show: true,
        fontSize: 16,
        fontWeight: 'bold'
      }
    },
    labelLine: { show: false },
    data: orderStats.value.statusDistribution.map((item, index) => ({
      name: item.status,
      value: item.count,
      itemStyle: {
        color: ['#3b82f6', '#f59e0b', '#8b5cf6', '#22c55e', '#ef4444'][index] || '#999'
      }
    }))
  }]
}))

// 商家申请状态饼图
const applicationPieOption = computed(() => ({
  tooltip: {
    trigger: 'item',
    formatter: '{b}: {c} ({d}%)'
  },
  legend: {
    orient: 'vertical',
    right: 10,
    top: 'center',
    textStyle: { color: '#666' }
  },
  series: [{
    type: 'pie',
    radius: ['40%', '70%'],
    center: ['40%', '50%'],
    avoidLabelOverlap: false,
    itemStyle: {
      borderRadius: 8,
      borderColor: '#fff',
      borderWidth: 2
    },
    label: {
      show: false,
      position: 'center'
    },
    emphasis: {
      label: {
        show: true,
        fontSize: 16,
        fontWeight: 'bold'
      }
    },
    labelLine: { show: false },
    data: storeStats.value.applicationStatusDistribution.map((item, index) => ({
      name: item.status,
      value: item.count,
      itemStyle: {
        color: ['#f59e0b', '#3b82f6', '#22c55e', '#ef4444'][index]
      }
    }))
  }]
}))

onMounted(() => {
  loadAllData()
  startHealthPolling()
})

onUnmounted(() => {
  stopHealthPolling()
})
</script>

<style scoped>
.dashboard-container {
  padding: 24px;
  background: #f5f7fa;
  min-height: 100vh;
}

.page-header {
  margin-bottom: 24px;
}

.page-title {
  font-size: 28px;
  font-weight: 600;
  color: #1f2937;
  margin: 0;
}

.page-subtitle {
  font-size: 14px;
  color: #6b7280;
  margin: 8px 0 0 0;
}

.loading-container {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 80px 0;
}

.content-container {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.section {
  background: #fff;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.08);
}

.section-title {
  font-size: 16px;
  font-weight: 600;
  color: #1f2937;
  margin: 0 0 16px 0;
  display: flex;
  align-items: center;
}

.title-icon {
  width: 4px;
  height: 16px;
  border-radius: 2px;
  margin-right: 10px;
}

/* 核心指标卡片 */
.stat-card {
  display: flex;
  align-items: center;
  padding: 20px;
  border-radius: 12px;
  background: linear-gradient(135deg, #f8fafc 0%, #f1f5f9 100%);
  transition: all 0.3s ease;
}

.stat-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.1);
}

.stat-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 16px;
  font-size: 22px;
}

.stat-card-blue .stat-icon { background: #dbeafe; color: #3b82f6; }
.stat-card-red .stat-icon { background: #fee2e2; color: #ef4444; }
.stat-card-orange .stat-icon { background: #fef3c7; color: #f59e0b; }
.stat-card-green .stat-icon { background: #d1fae5; color: #10b981; }
.stat-card-purple .stat-icon { background: #ede9fe; color: #8b5cf6; }
.stat-card-cyan .stat-icon { background: #cffafe; color: #06b6d4; }

.stat-content {
  flex: 1;
}

.stat-label {
  font-size: 13px;
  color: #6b7280;
  margin-bottom: 4px;
}

.stat-value {
  font-size: 26px;
  font-weight: 700;
  color: #1f2937;
}

.stat-trend {
  font-size: 12px;
  color: #9ca3af;
  margin-top: 4px;
}

.trend-up {
  color: #10b981;
  font-weight: 500;
}

.trend-green {
  color: #10b981;
  font-weight: 500;
}

/* ���处理事项卡片 */
.pending-card {
  display: flex;
  align-items: center;
  padding: 16px;
  border-radius: 10px;
  background: #fff;
  border: 1px solid #e5e7eb;
  transition: all 0.3s ease;
}

.pending-card:hover {
  border-color: #d1d5db;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
}

.pending-icon {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 14px;
  font-size: 18px;
}

.pending-card-yellow .pending-icon { background: #fef3c7; color: #f59e0b; }
.pending-card-blue .pending-icon { background: #dbeafe; color: #3b82f6; }
.pending-card-red .pending-icon { background: #fee2e2; color: #ef4444; }
.pending-card-green .pending-icon { background: #d1fae5; color: #10b981; }

.pending-info {
  flex: 1;
}

.pending-value {
  font-size: 24px;
  font-weight: 600;
  color: #1f2937;
}

.pending-label {
  font-size: 12px;
  color: #6b7280;
}

/* 图表卡片 */
.chart-card {
  background: #fff;
  border-radius: 12px;
  padding: 16px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.08);
  height: 340px;
}

.chart-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.chart-title {
  font-size: 15px;
  font-weight: 600;
  color: #1f2937;
}

.chart-subtitle {
  font-size: 12px;
  color: #9ca3af;
}

.chart {
  width: 100%;
  height: 280px;
}

/* 系统状态卡片 */
.system-card {
  display: flex;
  align-items: center;
  padding: 16px;
  background: #fff;
  border-radius: 10px;
  border: 1px solid #e5e7eb;
}

.system-icon {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: #f3f4f6;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 14px;
  font-size: 18px;
  color: #4b5563;
}

.system-info {
  flex: 1;
}

.system-label {
  font-size: 12px;
  color: #6b7280;
}

.system-status {
  font-size: 14px;
  font-weight: 600;
  margin-top: 2px;
}

.system-status.success {
  color: #10b981;
}

.system-value {
  font-size: 16px;
  font-weight: 600;
  color: #1f2937;
  margin-top: 2px;
}

.system-status.warning {
  color: #f59e0b;
}

.system-status.danger {
  color: #ef4444;
}

.system-status.unknown {
  color: #6b7280;
}

.system-hint {
  margin-top: 4px;
  font-size: 11px;
  color: #9ca3af;
}

.health-section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
  gap: 8px;
  flex-wrap: wrap;
}

.health-title {
  margin-bottom: 0;
}

.health-meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.health-pulse {
  width: 10px;
  height: 10px;
  border-radius: 999px;
  background: #d1d5db;
  position: relative;
}

.health-pulse.active {
  background: #22c55e;
  box-shadow: 0 0 0 0 rgba(34, 197, 94, 0.4);
  animation: pulse 1.5s infinite;
}

@keyframes pulse {
  0% {
    box-shadow: 0 0 0 0 rgba(34, 197, 94, 0.4);
  }
  70% {
    box-shadow: 0 0 0 6px rgba(34, 197, 94, 0);
  }
  100% {
    box-shadow: 0 0 0 0 rgba(34, 197, 94, 0);
  }
}

.health-chart-wrap {
  margin-top: 16px;
}

.health-chart {
  height: 260px;
}

/* 响应式调整 */
@media (max-width: 768px) {
  .stat-card {
    padding: 14px;
  }

  .stat-value {
    font-size: 20px;
  }

  .chart-card {
    height: 300px;
  }

  .chart {
    height: 240px;
  }
}
</style>