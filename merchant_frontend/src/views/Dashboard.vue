<template>
  <div class="dashboard">
    <!-- 概览页面内容 -->
    <el-row :gutter="20" class="stats-row">
      <el-col :span="6">
        <el-card class="stats-card" v-loading="loadingStats">
          <template #header>
            <div class="card-header">
              <el-icon><Box /></el-icon>
              <span>商品数量</span>
            </div>
          </template>
          <div class="stat-value">{{ stats.products }}</div>
          <div class="stat-label">个商品</div>
        </el-card>
      </el-col>

      <el-col :span="6">
        <el-card class="stats-card" v-loading="loadingStats">
          <template #header>
            <div class="card-header">
              <el-icon><Grid /></el-icon>
              <span>商品分类</span>
            </div>
          </template>
          <div class="stat-value">{{ stats.categories }}</div>
          <div class="stat-label">个分类</div>
        </el-card>
      </el-col>

      <el-col :span="6">
        <el-card class="stats-card" v-loading="loadingStats">
          <template #header>
            <div class="card-header">
              <el-icon><Money /></el-icon>
              <span>今日销售额</span>
            </div>
          </template>
          <div class="stat-value">¥{{ stats.todaySales }}</div>
          <div class="stat-label">今日销售额</div>
        </el-card>
      </el-col>

      <el-col :span="6">
        <el-card class="stats-card" v-loading="loadingStats">
          <template #header>
            <div class="card-header">
              <el-icon><ShoppingCart /></el-icon>
              <span>今日订单</span>
            </div>
          </template>
          <div class="stat-value">{{ stats.todayOrders }}</div>
          <div class="stat-label">个订单</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 第二行统计 -->
    <el-row :gutter="20" class="stats-row">
      <el-col :span="6">
        <el-card class="stats-card" v-loading="loadingStats">
          <template #header>
            <div class="card-header">
              <el-icon><TrendCharts /></el-icon>
              <span>累计销售额</span>
            </div>
          </template>
          <div class="stat-value">¥{{ stats.totalSales }}</div>
          <div class="stat-label">总销售额</div>
        </el-card>
      </el-col>

      <el-col :span="6">
        <el-card class="stats-card" v-loading="loadingStats">
          <template #header>
            <div class="card-header">
              <el-icon><List /></el-icon>
              <span>累计订单</span>
            </div>
          </template>
          <div class="stat-value">{{ stats.orders }}</div>
          <div class="stat-label">个订单</div>
        </el-card>
      </el-col>

      <el-col :span="6">
        <el-card class="stats-card" v-loading="loadingStats">
          <template #header>
            <div class="card-header">
              <el-icon><DataLine /></el-icon>
              <span>平均客单价</span>
            </div>
          </template>
          <div class="stat-value">¥{{ averageOrderValue }}</div>
          <div class="stat-label">平均客单价</div>
        </el-card>
      </el-col>

      <el-col :span="6">
        <el-card class="stats-card" v-loading="loadingStats">
          <template #header>
            <div class="card-header">
              <el-icon><Timer /></el-icon>
              <span>店铺运行天数</span>
            </div>
          </template>
          <div class="stat-value">{{ storeDays }}</div>
          <div class="stat-label">天</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 图表区域 -->
    <el-row :gutter="20" class="chart-row">
      <!-- 销售趋势折线图 -->
      <el-col :span="16">
        <el-card class="chart-card">
          <template #header>
            <div class="card-header">
              <el-icon><TrendCharts /></el-icon>
              <span>销售趋势</span>
              <div class="chart-time-selector">
                <el-radio-group v-model="trendDays" size="small" @change="loadSalesTrend">
                  <el-radio-button :label="7">近7天</el-radio-button>
                  <el-radio-button :label="14">近14天</el-radio-button>
                  <el-radio-button :label="30">近30天</el-radio-button>
                </el-radio-group>
              </div>
            </div>
          </template>
          <div ref="salesTrendChartRef" class="chart-container"></div>
        </el-card>
      </el-col>

      <!-- 订单状态分布饼图 -->
      <el-col :span="8">
        <el-card class="chart-card">
          <template #header>
            <div class="card-header">
              <el-icon><PieChart /></el-icon>
              <span>订单状态分布</span>
            </div>
          </template>
          <div ref="orderStatusChartRef" class="chart-container"></div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="20" class="chart-row">
      <!-- 退款趋势统计折线图 -->
      <el-col :span="12">
        <el-card class="chart-card">
          <template #header>
            <div class="card-header">
              <el-icon><DataLine /></el-icon>
              <span>退款趋势统计</span>
            </div>
          </template>
          <div ref="categoryRatioChartRef" class="chart-container"></div>
        </el-card>
      </el-col>

      <!-- 销售与订单对比图 -->
      <el-col :span="12">
        <el-card class="chart-card">
          <template #header>
            <div class="card-header">
              <el-icon><Histogram /></el-icon>
              <span>销售与订单对比</span>
            </div>
          </template>
          <div ref="salesOrderChartRef" class="chart-container"></div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 最近活动 -->
    <el-card class="activity-card" style="margin-top: 20px">
      <template #header>
        <div class="card-header">
          <el-icon><Clock /></el-icon>
          <span>最近活动</span>
        </div>
      </template>

      <el-timeline v-loading="loadingActivities">
        <el-timeline-item
          v-for="activity in recentActivities"
          :key="activity.id"
          :timestamp="activity.time"
        >
          {{ activity.description }}
        </el-timeline-item>
      </el-timeline>

      <!-- 加载更多按钮 -->
      <div v-if="activitiesHasNext" class="text-center mt-4">
        <el-button
          type="text"
          :loading="loadingMore"
          @click="loadMoreActivities"
        >
          加载更多活动记录
        </el-button>
      </div>

      <!-- 无数据状态 -->
      <el-empty v-if="!loadingActivities && recentActivities.length === 0" description="暂无活动记录" :image-size="80" />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, computed, nextTick, onBeforeUnmount } from 'vue'
import * as echarts from 'echarts'
import {
  Box,
  Grid,
  Money,
  Clock,
  ShoppingCart,
  TrendCharts,
  List,
  DataLine,
  Timer,
  PieChart,
  Histogram
} from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { authApi } from '../api/auth'

const stats = ref({
  products: 0,
  categories: 0,
  todaySales: 0.0,
  totalSales: 0.0,
  orders: 0,
  todayOrders: 0
})

const storeInfo = ref(null)

const recentActivities = ref([])
const activitiesPage = ref(0)
const activitiesSize = ref(10)
const activitiesTotal = ref(0)
const activitiesHasNext = ref(false)
const loadingStats = ref(false)
const loadingActivities = ref(false)
const loadingMore = ref(false)

// 计算平均客单价
const averageOrderValue = computed(() => {
  if (stats.value.orders === 0) return '0.00'
  return (stats.value.totalSales / stats.value.orders).toFixed(2)
})

// 计算店铺运行天数
const storeDays = computed(() => {
  if (!storeInfo.value?.createdAt) {
    return 0
  }

  const storeCreateDate = new Date(storeInfo.value.createdAt)
  const today = new Date()

  // 如果创建日期无效，返回0
  if (isNaN(storeCreateDate.getTime())) {
    return 0
  }

  const diffTime = Math.abs(today.getTime() - storeCreateDate.getTime())
  const diffDays = Math.ceil(diffTime / (1000 * 60 * 60 * 24))
  return diffDays
})

onMounted(() => {
  // 检查用户是否已登录
  const token = localStorage.getItem('merchant_token')
  if (!token) {
    console.log('No token found, redirecting to login')
    // 这里可以选择重定向到登录页面或者显示提示
    ElMessage.warning('请先登录')
    return
  }

  // 立即从本地存储加载店铺信息（无延迟）
  loadStoreInfoFromStorage()

  // 异步从后端获取最新的店铺信息（包括创建时间）
  loadStoreInfo()

  // 延迟加载非关键数据，避免阻塞页面渲染
  // 使用 requestIdleCallback 或 setTimeout 延迟加载
  if ('requestIdleCallback' in window) {
    requestIdleCallback(() => {
      // 优先加载统计数据（用户最关心）
      loadStats()
    }, { timeout: 500 })

    requestIdleCallback(() => {
      // 初始化图表
      initCharts()
    }, { timeout: 800 })

    requestIdleCallback(() => {
      // 延迟加载活动数据（优先级较低）
      loadRecentActivities()
    }, { timeout: 1500 })
  } else {
    // 降级方案
    setTimeout(() => {
      loadStats()
    }, 100)

    setTimeout(() => {
      initCharts()
    }, 300)

    setTimeout(() => {
      loadRecentActivities()
    }, 500)
  }

  // 监听窗口大小变化
  window.addEventListener('resize', handleResize)
})

// 组件卸载时清理
onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  salesTrendChart?.dispose()
  orderStatusChart?.dispose()
  categoryRatioChart?.dispose()
  salesOrderChart?.dispose()
})

// 从本地存储加载店铺信息（立即显示）
const loadStoreInfoFromStorage = () => {
  try {
    const storeData = localStorage.getItem('merchant_store')
    if (storeData) {
      storeInfo.value = JSON.parse(storeData)
      // 同时更新店铺运行天数
      // storeDays 会在 computed 中自动更新
    }
  } catch (error) {
    console.error('从本地存储加载店铺信息失败:', error)
  }
}

const loadStoreInfo = async () => {
  try {
    console.log('开始加载店铺信息...')
    const data = await authApi.getStoreInfo()
    console.log('获取到的店铺信息:', data)
    storeInfo.value = data
    // 同时更新本地存储
    localStorage.setItem('merchant_store', JSON.stringify(data))
  } catch (error) {
    console.error('加载店铺信息失败:', error)
    console.error('错误详情:', error.response?.data || error.message)
    // 不显示错误提示，首次加载失败可以接受
  }
}

const loadStats = async () => {
  loadingStats.value = true
  try {
    console.log('开始加载统计数据...')
    const token = localStorage.getItem('merchant_token')
    console.log('当前token:', token ? token.substring(0, 20) + '...' : '无token')
    const data = await authApi.getDashboardStats()
    console.log('获取到的统计数据:', data)
    stats.value = data
  } catch (error) {
    console.error('加载统计数据失败:', error)
    console.error('错误详情:', error.response?.data || error.message)
    // 不显示错误提示，避免干扰用户，首次加载失败可以接受
  } finally {
    loadingStats.value = false
  }
}

// 图表相关状态
const trendDays = ref(7)
const salesTrendChartRef = ref<HTMLElement>()
const orderStatusChartRef = ref<HTMLElement>()
const categoryRatioChartRef = ref<HTMLElement>()
const salesOrderChartRef = ref<HTMLElement>()
let salesTrendChart: echarts.ECharts | null = null
let orderStatusChart: echarts.ECharts | null = null
let categoryRatioChart: echarts.ECharts | null = null
let salesOrderChart: echarts.ECharts | null = null
const loadingCharts = ref(false)

// 加载销售趋势数据
const loadSalesTrend = async () => {
  try {
    const data = await authApi.getSalesTrend(trendDays.value)
    if (salesTrendChart) {
      const dates = data.map((item: any) => item.date.slice(5))
      const sales = data.map((item: any) => item.sales)
      const orderCounts = data.map((item: any) => item.orderCount)

      salesTrendChart.setOption({
        tooltip: {
          trigger: 'axis',
          axisPointer: { type: 'cross' }
        },
        legend: {
          data: ['销售额', '订单数'],
          bottom: 0
        },
        grid: {
          left: '3%',
          right: '4%',
          bottom: '15%',
          top: '10%',
          containLabel: true
        },
        xAxis: {
          type: 'category',
          data: dates,
          axisLine: { lineStyle: { color: '#e4e7ed' } },
          axisLabel: { color: '#606266' }
        },
        yAxis: [
          {
            type: 'value',
            name: '销售额(元)',
            axisLine: { show: false },
            axisLabel: { color: '#606266' },
            splitLine: { lineStyle: { color: '#f0f2f5' } }
          },
          {
            type: 'value',
            name: '订单数',
            axisLine: { show: false },
            axisLabel: { color: '#606266' },
            splitLine: { show: false }
          }
        ],
        series: [
          {
            name: '销售额',
            type: 'line',
            smooth: true,
            data: sales,
            itemStyle: { color: '#409eff' },
            areaStyle: {
              color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
                { offset: 0, color: 'rgba(64, 158, 255, 0.3)' },
                { offset: 1, color: 'rgba(64, 158, 255, 0.05)' }
              ])
            }
          },
          {
            name: '订单数',
            type: 'line',
            yAxisIndex: 1,
            smooth: true,
            data: orderCounts,
            itemStyle: { color: '#67c23a' }
          }
        ]
      })
    }
  } catch (error) {
    console.error('加载销售趋势失败:', error)
  }
}

// 订单状态映射（英文 -> 中文）
const ORDER_STATUS_MAP: Record<string, string> = {
  'PENDING': '待支付',
  'PENDING_SHIPPED': '待发货',
  'SHIPPED': '已发货',
  'DELIVERED': '已送达',
  'COMPLETED': '已完成',
  'CANCELLED': '已取消',
  'REFUNDED': '已退款',
  'REFUND_PENDING': '退款中',
  'REFUND_REJECTED': '拒绝退款',
  'PARTIAL_REFUND_COMPLETED': '部分退款完成',
  'EXPIRED': '已过期'
}

// 状态对应颜色（所有状态使用有明显区别的颜色）
const ORDER_STATUS_COLORS: Record<string, string> = {
  'PENDING': '#FF6B6B',              // 红色 - 待支付（需用户操作）
  'PENDING_SHIPPED': '#FFA500',       // 橙色 - 待发货（需商家发货）
  'SHIPPED': '#4DABF7',              // 蓝色 - 已发货（运输中）
  'DELIVERED': '#69DB7C',           // 浅绿色 - 已送达
  'COMPLETED': '#2DC653',           // 深绿色 - 已完成
  'CANCELLED': '#ADB5BD',           // 灰色 - 已取消
  'REFUNDED': '#9775FA',            // 紫色 - 已退款
  'REFUND_PENDING': '#FF922B',      // 橙黄色 - 退款中
  'REFUND_REJECTED': '#E8590C',      // 深橙色 - 拒绝退款
  'PARTIAL_REFUND_COMPLETED': '#748FFC', // 靛蓝色 - 部分退款完成
  'EXPIRED': '#868E96'              // 深灰色 - 已过期
}

// 加载订单状态分布
const loadOrderStatus = async () => {
  try {
    const data = await authApi.getOrderStatus()
    if (orderStatusChart && data.length > 0) {
      // 后端已返回中文名称(name)和英文状态码(status)
      const chartData = data.map((item: any) => ({
        name: item.name,  // 后端返回的中文名称
        value: item.value,
        statusKey: item.status  // 后端返回的英文状态码，用于颜色查找
      }))

      orderStatusChart.setOption({
        tooltip: {
          trigger: 'item',
          formatter: '{b}: {c} 单 ({d}%)'
        },
        legend: {
          orient: 'vertical',
          right: 10,
          top: 'center',
          itemWidth: 12,
          itemHeight: 12,
          textStyle: { color: '#606266', fontSize: 12 }
        },
        series: [
          {
            type: 'pie',
            radius: ['40%', '70%'],
            center: ['35%', '50%'],
            avoidLabelOverlap: false,
            itemStyle: {
              borderRadius: 6,
              borderColor: '#fff',
              borderWidth: 2
            },
            label: { show: false },
            emphasis: {
              label: { show: false }
            },
            labelLine: { show: false },
            data: chartData.map((item: any, index: number) => ({
              ...item,
              itemStyle: { color: ORDER_STATUS_COLORS[item.statusKey] || ORDER_STATUS_COLORS[item.name] || '#909399' }
            }))
          }
        ]
      })
    } else if (orderStatusChart) {
      orderStatusChart.setOption({
        title: {
          text: '暂无订单数据',
          left: 'center',
          top: 'center',
          textStyle: { color: '#909399', fontSize: 14 }
        },
        series: [{ type: 'pie', data: [] }]
      })
    }
  } catch (error) {
    console.error('加载订单状态失败:', error)
  }
}

// 加载退款趋势统计
const loadRefundTrend = async () => {
  try {
    const data = await authApi.getRefundTrend(30)

    // 生成最近30天的日期
    const dates: string[] = []
    const today = new Date()
    for (let i = 29; i >= 0; i--) {
      const d = new Date(today)
      d.setDate(d.getDate() - i)
      const month = String(d.getMonth() + 1).padStart(2, '0')
      const day = String(d.getDate()).padStart(2, '0')
      dates.push(`${month}-${day}`)
    }

    // 将返回的数据转换成日期 key
    const dataMap = new Map()
    data.forEach((item: any) => {
      const dateKey = item.date.slice(5) // MM-DD 格式
      dataMap.set(dateKey, item)
    })

    // 填充数据，没有数据的日期为0
    const refundCounts = dates.map(d => dataMap.get(d)?.refundCount || 0)
    const refundAmounts = dates.map(d => dataMap.get(d)?.refundAmount || 0)
    const pendingCounts = dates.map(d => dataMap.get(d)?.pendingCount || 0)
    const approvedCounts = dates.map(d => dataMap.get(d)?.approvedCount || 0)
    const rejectedCounts = dates.map(d => dataMap.get(d)?.rejectedCount || 0)

    if (categoryRatioChart) {
      categoryRatioChart.setOption({
        tooltip: {
          trigger: 'axis',
          axisPointer: { type: 'cross' }
        },
        legend: {
          data: ['退款笔数', '退款金额', '待处理', '已通过', '已拒绝'],
          bottom: 0
        },
        grid: {
          left: '3%',
          right: '4%',
          bottom: '15%',
          top: '10%',
          containLabel: true
        },
        xAxis: {
          type: 'category',
          data: dates,
          axisLine: { lineStyle: { color: '#e4e7ed' } },
          axisLabel: { color: '#606266', rotate: 45 }
        },
        yAxis: [
          {
            type: 'value',
            name: '退款笔数',
            axisLine: { lineStyle: { color: '#409eff' } },
            axisLabel: { color: '#606266' },
            splitLine: { lineStyle: { color: '#f0f0f0' } }
          },
          {
            type: 'value',
            name: '退款金额(元)',
            axisLine: { lineStyle: { color: '#67c23a' } },
            axisLabel: {
              color: '#606266',
              formatter: (value: number) => '¥' + value.toFixed(0)
            },
            splitLine: { show: false }
          }
        ],
        series: [
          {
            name: '退款笔数',
            type: 'line',
            data: refundCounts,
            smooth: true,
            itemStyle: { color: '#409eff' },
            lineStyle: { width: 2 }
          },
          {
            name: '退款金额',
            type: 'line',
            yAxisIndex: 1,
            data: refundAmounts,
            smooth: true,
            itemStyle: { color: '#67c23a' },
            lineStyle: { width: 2 }
          },
          {
            name: '待处理',
            type: 'line',
            data: pendingCounts,
            smooth: true,
            itemStyle: { color: '#e6a23c' },
            lineStyle: { width: 2 }
          },
          {
            name: '已通过',
            type: 'line',
            data: approvedCounts,
            smooth: true,
            itemStyle: { color: '#67c23a' },
            lineStyle: { width: 2 }
          },
          {
            name: '已拒绝',
            type: 'line',
            data: rejectedCounts,
            smooth: true,
            itemStyle: { color: '#f56c6c' },
            lineStyle: { width: 2 }
          }
        ]
      })
    }
  } catch (error) {
    console.error('加载退款趋势失败:', error)
  }
}

// 加载销售与订单对比数据（使用销售趋势数据）
const loadSalesOrderCompare = async () => {
  try {
    const data = await authApi.getSalesTrend(trendDays.value)
    if (salesOrderChart) {
      const dates = data.map((item: any) => item.date.slice(5))
      const sales = data.map((item: any) => item.sales)

      salesOrderChart.setOption({
        tooltip: {
          trigger: 'axis',
          axisPointer: { type: 'shadow' }
        },
        grid: {
          left: '3%',
          right: '4%',
          bottom: '10%',
          top: '15%',
          containLabel: true
        },
        xAxis: {
          type: 'category',
          data: dates,
          axisLine: { lineStyle: { color: '#e4e7ed' } },
          axisLabel: { color: '#606266', rotate: 45 }
        },
        yAxis: {
          type: 'value',
          name: '销售额(元)',
          axisLine: { show: false },
          axisLabel: { color: '#606266' },
          splitLine: { lineStyle: { color: '#f0f2f5' } }
        },
        series: [
          {
            name: '销售额',
            type: 'bar',
            data: sales,
            itemStyle: {
              color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
                { offset: 0, color: '#409eff' },
                { offset: 1, color: '#a0cfff' }
              ]),
              borderRadius: [4, 4, 0, 0]
            },
            barWidth: '60%'
          }
        ]
      })
    }
  } catch (error) {
    console.error('加载销售订单对比失败:', error)
  }
}

// 初始化所有图表
const initCharts = () => {
  nextTick(() => {
    if (salesTrendChartRef.value) {
      salesTrendChart = echarts.init(salesTrendChartRef.value)
      loadSalesTrend()
    }
    if (orderStatusChartRef.value) {
      orderStatusChart = echarts.init(orderStatusChartRef.value)
      loadOrderStatus()
    }
    if (categoryRatioChartRef.value) {
      categoryRatioChart = echarts.init(categoryRatioChartRef.value)
      loadRefundTrend()
    }
    if (salesOrderChartRef.value) {
      salesOrderChart = echarts.init(salesOrderChartRef.value)
      loadSalesOrderCompare()
    }
  })
}

// 窗口大小变化时重新调整图表
const handleResize = () => {
  salesTrendChart?.resize()
  orderStatusChart?.resize()
  categoryRatioChart?.resize()
  salesOrderChart?.resize()
}

const loadRecentActivities = async (reset: boolean = true) => {
  if (reset) {
    loadingActivities.value = true
    activitiesPage.value = 0
    recentActivities.value = []
  } else {
    loadingMore.value = true
  }

  try {
    console.log(`加载活动数据: page=${activitiesPage.value}, size=${activitiesSize.value}, reset=${reset}`)
    const token = localStorage.getItem('merchant_token')
    console.log('当前token:', token ? token.substring(0, 20) + '...' : '无token')

    const data = await authApi.getRecentActivities({
      page: activitiesPage.value,
      size: activitiesSize.value
    })

    console.log('获取到的活动数据:', data)

    if (reset) {
      recentActivities.value = data.activities
    } else {
      // 合并新数据
      recentActivities.value.splice(recentActivities.value.length, 0, ...data.activities)
    }

    activitiesTotal.value = data.total
    activitiesHasNext.value = (activitiesPage.value + 1) * activitiesSize.value < data.total

    // 只在成功加载且有数据时才增加页码
    if (data.activities.length > 0) {
      activitiesPage.value++
    }
  } catch (error) {
    console.error('加载活动数据失败:', error)
    console.error('错误详情:', error.response?.data || error.message)
    // 不显示错误提示，避免干扰用户
    recentActivities.value = []
    activitiesTotal.value = 0
    activitiesHasNext.value = false
  } finally {
    loadingActivities.value = false
    loadingMore.value = false
  }
}

const loadMoreActivities = () => {
  loadRecentActivities(false)
}
</script>

<style scoped>
.dashboard {
  padding: 20px;
}

.stats-row {
  margin-bottom: 20px;
}

.chart-row {
  margin-bottom: 20px;
}

.chart-card {
  height: 400px;
}

.chart-card :deep(.el-card__header) {
  padding: 12px 20px;
}

.chart-card :deep(.el-card__body) {
  padding: 10px 20px 20px;
  height: calc(100% - 60px);
}

.chart-container {
  width: 100%;
  height: 320px;
}

.chart-time-selector {
  margin-left: auto;
}

.chart-time-selector :deep(.el-radio-group) {
  margin-right: 0;
}

.stats-card {
  transition: all 0.3s ease;
}

.stats-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 20px rgba(0, 0, 0, 0.1);
}

.card-header {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  color: #409eff;
}

.stat-value {
  font-size: 32px;
  font-weight: bold;
  color: #262626;
  margin: 10px 0;
}

.stat-label {
  color: #8c8c8c;
  font-size: 14px;
}

.activity-card .card-header {
  color: #409eff;
}

:deep(.el-timeline-item__timestamp) {
  color: #8c8c8c;
  font-size: 12px;
}

.pagination-container {
  display: flex;
  justify-content: center;
  align-items: center;
}
</style>