import api from './config'

// 仪表板核心统计数据接口
export interface DashboardStats {
  // 用户统计
  totalUsers: number
  todayRegisteredUsers: number
  activeUsers: number
  userGrowthRate: number

  // 视频统计
  totalVideos: number
  todayUploadedVideos: number
  pendingVideos: number
  approvedVideos: number
  rejectedVideos: number

  // 商家/店铺统计
  totalStores: number
  activeStores: number
  pendingApplications: number
  approvedApplications: number
  rejectedApplications: number

  // 商品统计
  totalProducts: number
  activeProducts: number
  todayProducts: number

  // 订单统计
  totalOrders: number
  todayOrders: number
  pendingOrders: number
  completedOrders: number

  // 直播统计
  totalLiveRooms: number
  activeLiveRooms: number
  totalViewers: number

  // 举报统计
  pendingReports: number
  todayReports: number
  handledReports: number

  // 互动统计
  todayLikes: number
  todayComments: number
  totalComments: number

  // 分类统计
  totalCategories: number

  // 管理员统计
  totalAdminUsers: number
  activeAdminUsers: number
}

// 用户统计数据
export interface UserStats {
  userTrend: Array<{
    date: string
    count: number
  }>
  genderDistribution: Array<{
    gender: string
    count: number
  }>
  monthlyRegistration: Array<{
    month: string
    count: number
  }>
}

// 视频统计数据
export interface VideoStats {
  videoTrend: Array<{
    date: string
    count: number
  }>
  auditDistribution: Array<{
    status: string
    count: number
  }>
  popularityDistribution: Array<{
    range: string
    count: number
  }>
  statusDistribution: Array<{
    status: string
    count: number
  }>
}

// 互动统计数据
export interface InteractionStats {
  interactionTrend: Array<{
    date: string
    likes: number
    comments: number
    shares: number
  }>
  interactionTypeDistribution: Array<{
    type: string
    count: number
  }>
}

// 订单统计数据
export interface OrderStats {
  orderTrend: Array<{
    date: string
    count: number
  }>
  statusDistribution: Array<{
    status: string
    count: number
  }>
}

// 商家/店铺统计数据
export interface StoreStats {
  storeTrend: Array<{
    date: string
    count: number
  }>
  statusDistribution: Array<{
    status: string
    count: number
  }>
  applicationStatusDistribution: Array<{
    status: string
    count: number
  }>
}

// 系统状态数据（后端真实探测）
export interface SystemStatus {
  databaseStatus: string
  lastHealthCheck: string
  databaseMessage?: string
  cacheStatus: string
  cacheHitRate: number | null
  cacheMessage?: string
  cpuUsage: number
  memoryUsage: number
  diskUsage: number
  diskPath?: string
  jvmHeapUsage?: number
  jvmHeapUsedMb?: number
  jvmHeapMaxMb?: number | null
  serverTime?: number
  /** 下行字节/秒（真实网卡，与 CPU 无关） */
  networkRecvBps?: number
  /** 上行字节/秒 */
  networkSentBps?: number
  /** 总吞吐 B/s */
  networkTotalBps?: number
  /** 第二次起才有有效速率（与上次请求差分） */
  networkReady?: boolean
}

/**
 * 获取仪表板核心统计数据
 */
export const getDashboardStats = async (): Promise<DashboardStats> => {
  const response = await api.get('/api/dashboard/stats')
  return response.data
}

/**
 * 获取用户统计数据（用于图表）
 */
export const getUserStats = async (): Promise<UserStats> => {
  const response = await api.get('/api/dashboard/stats/users')
  return response.data
}

/**
 * 获取视频统计数据（用于图表）
 */
export const getVideoStats = async (): Promise<VideoStats> => {
  const response = await api.get('/api/dashboard/stats/videos')
  return response.data
}

/**
 * 获取互动统计数据（用于图表）
 */
export const getInteractionStats = async (): Promise<InteractionStats> => {
  const response = await api.get('/api/dashboard/stats/interactions')
  return response.data
}

/**
 * 获取订单统计数据（用于图表）
 */
export const getOrderStats = async (): Promise<OrderStats> => {
  const response = await api.get('/api/dashboard/stats/orders')
  return response.data
}

/**
 * 获取商家/店铺统计数据（用于图表）
 */
export const getStoreStats = async (): Promise<StoreStats> => {
  const response = await api.get('/api/dashboard/stats/stores')
  return response.data
}

/**
 * 获取系统状态信息
 */
export const getSystemStatus = async (): Promise<SystemStatus> => {
  // 系统健康轮询允许稍长超时时间，避免偶发抖动导致频繁报错
  const response = await api.get('/api/dashboard/system/status', {
    timeout: 20000
  })
  return response.data
}