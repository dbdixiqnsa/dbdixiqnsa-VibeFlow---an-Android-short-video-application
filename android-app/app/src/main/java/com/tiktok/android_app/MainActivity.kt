package com.tiktok.android_app

import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.LayoutInflater
import android.content.Intent
import android.content.res.ColorStateList
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.AnimationUtils
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RelativeLayout
import android.widget.TextView
import android.view.Gravity
import android.widget.ScrollView
import android.view.ViewTreeObserver
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import android.provider.Settings
import android.net.Uri
import android.os.Build
import android.Manifest
import android.graphics.Typeface
import androidx.core.app.ActivityCompat
import android.widget.HorizontalScrollView
import android.widget.PopupWindow
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.google.zxing.qrcode.encoder.QRCode
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.viewpager2.widget.ViewPager2
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationItemView
import com.google.android.material.bottomnavigation.BottomNavigationMenuView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.tiktok.android_app.adapter.TiktokAdapter
import com.tiktok.android_app.adapter.MessageThreadAdapter
import com.tiktok.android_app.data.MockDataGenerator
import com.tiktok.android_app.manager.VideoCachePreloadManager
import com.tiktok.android_app.manager.VideoCacheManager
import com.tiktok.android_app.manager.VideoProgressManager
import com.tiktok.android_app.utils.PerformanceMonitor
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.model.User
import com.tiktok.android_app.model.MessageThread
import com.tiktok.android_app.ui.BottomSheetCommentFragment
import com.tiktok.android_app.ui.ShareBottomSheetFragment
import com.tiktok.android_app.ui.ShareFriendsBottomSheetFragment
import com.tiktok.android_app.utils.SpacingItemDecoration
import com.tiktok.android_app.utils.ImageLoader
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.widget.CircleImageView
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.ChatApiService
import com.tiktok.android_app.network.MessagePageApiService
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.UserProfileResponse
import com.tiktok.android_app.UserProfileActivity
import com.tiktok.android_app.LoginActivity
import com.tiktok.android_app.network.VideoApiService
import com.tiktok.android_app.network.RecommendApiService
import com.tiktok.android_app.network.ReportApiService
import com.tiktok.android_app.network.ReportReason
import com.tiktok.android_app.network.RecommendResponse
import com.tiktok.android_app.utils.BehaviorReporter
import com.tiktok.android_app.network.VideoItem
import com.tiktok.android_app.adapter.VideoGridAdapter
import com.tiktok.android_app.utils.JwtUtils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/**
 * 主Activity - 抖音风格的全屏视频播放界面
 * 实现全屏视频播放、上下滑动切换、双击点赞等功能
 */
class MainActivity : AppCompatActivity() {

    private val PREFS_NAME = "user_prefs"
    private val PREF_KEY_BACKGROUND_COVER = "background_cover_url"
    
    companion object {
        private const val TAG = "TikTokMainActivity"

        // 页面状态跟踪，用于控制视频播放器初始化
        @Volatile
        @JvmStatic
        var isOnHomePage: Boolean = true

        // 标记是否正在启动其他 Activity（用于避免在 onStop 中错误清理播放器）
        @Volatile
        @JvmStatic
        var isStartingOtherActivity: Boolean = false
    }
    
    private lateinit var videoViewPager: ViewPager2
    private lateinit var noVideoTipContainer: LinearLayout
    private lateinit var noVideoTipText: TextView
    private lateinit var tiktokAdapter: TiktokAdapter
    private lateinit var videoCachePreloadManager: VideoCachePreloadManager
    private lateinit var videoCacheManager: VideoCacheManager
    private lateinit var videoProgressManager: VideoProgressManager
    private lateinit var bottomNavigationView: BottomNavigationView
    private lateinit var videoProgressBar: SeekBar
    private lateinit var videoTimeDisplay: TextView
    private lateinit var homeContainer: View

    // 2倍速状态相关变量
    private var originalHomeTitle: String = "首页"
    private var isHomeButtonAnimating = false
    private lateinit var messagesContainer: View
    private lateinit var profileContainer: View
    private lateinit var ivMainCover: ImageView
    private lateinit var messagesRecyclerView: RecyclerView
    // 顶部关注用户故事容器（水平滚动）
    private lateinit var messageStoriesContainer: LinearLayout
    private lateinit var chatStatusUpdateReceiver: android.content.BroadcastReceiver
    private lateinit var profileAvatarView: CircleImageView
    private lateinit var profileDisplayName: TextView
    private lateinit var profileDouyinId: TextView
    private lateinit var profileBio: TextView
    private lateinit var profileFavoriteCount: TextView
    private lateinit var profileMutualFollowCount: TextView
    private lateinit var profileFollowerCount: TextView
    private lateinit var profileFollowingCount: TextView
    private lateinit var profileStatsCard: LinearLayout
    private lateinit var btnEditProfile: TextView
    private lateinit var profileSignature: TextView
    private lateinit var profileSignatureIcon: ImageView
    private lateinit var profileTopicTag: TextView
    private val REQUEST_CODE_EDIT_PROFILE = 3001
    private val REQUEST_CODE_VIDEO_UPLOAD = 3002
    private val REQUEST_CODE_VIDEO_PLAY = 3003
    // btnCreateMemory和privateWorksItem已从布局中移除
    private lateinit var profileTopActionGroup: View
    private lateinit var btnChangeCoverTopLeft: LinearLayout
    // friend adapters removed with friends page
    private lateinit var messageThreadAdapter: MessageThreadAdapter
    private var currentMessageThreads: MutableList<MessageThread> = mutableListOf() // 保存当前的消息线程数据

    // API服务
    private lateinit var userApiService: UserApiService
    private lateinit var messagePageApiService: MessagePageApiService
    private lateinit var chatApiService: ChatApiService
    private lateinit var videoApiService: VideoApiService
    private lateinit var recommendApiService: RecommendApiService
    private lateinit var reportApiService: ReportApiService

    // Feed 无限滚动分页状态
    private var feedCurrentPage = 1
    private var hotCurrentPage = 1  // 用于未登录用户的热门视频分页
    private var isLoadingHotVideos = false  // 标记是否正在加载热门视频（未登录用户）
    private var isFeedLoadingMore = false
    private var hasFeedMore = true

    // 关注视频分页状态
    private var followingCurrentPage = 1
    private var isLoadingFollowingVideos = false
    private var hasFollowingMore = true

    // 每个Tab独立的视频列表和播放位置
    private val recommendVideos = mutableListOf<Video>()
    private val followingVideos = mutableListOf<Video>()
    private val hotVideos = mutableListOf<Video>()
    private var recommendCurrentPosition = 0
    private var followingCurrentPosition = 0
    private var hotCurrentPosition = 0

    // 当前Feed类型：用于区分推荐、关注、热门
    private enum class FeedType { RECOMMEND, FOLLOWING, HOT }
    private var currentFeedType = FeedType.RECOMMEND

    // Feed 历史记录持久化
    private val FEED_PREFS = "feed_history"
    private val FEED_VIDEOS_KEY = "videos_json"
    private val MAX_HISTORY = 10_000 // 视频列表 ID 全量保存，最多 10000 条（内存充足时无实际限制）
    private val feedGson = Gson()

    // 视频网格相关变量
    private lateinit var videoGridRecyclerView: RecyclerView
    private lateinit var videoGridAdapter: VideoGridAdapter
    private var videoGridPage = 1
    private val videoGridPageSize = 15
    private var isVideoGridLoading = false
    private var hasMoreVideos = true
    private lateinit var loadMoreContainerWorks: View
    private lateinit var emptyContainerWorks: View

    // 推荐面板相关变量
    private lateinit var recommendRecyclerView: RecyclerView
    private lateinit var recommendAdapter: VideoGridAdapter
    private var recommendPage = 1
    private var isRecommendLoading = false
    private var hasMoreRecommend = true
    private lateinit var loadMoreContainerRecommend: View
    private lateinit var emptyContainerRecommend: View

    // 收藏面板相关变量
    private lateinit var collectionRecyclerView: RecyclerView
    private lateinit var collectionAdapter: VideoGridAdapter
    private var collectionPage = 1
    private var isCollectionLoading = false
    private var hasMoreCollection = true
    private lateinit var loadMoreContainerCollection: View
    private lateinit var emptyContainerCollection: View

    // 喜欢面板相关变量
    private lateinit var likesRecyclerView: RecyclerView
    private lateinit var likesAdapter: VideoGridAdapter
    private var likesPage = 1
    private var isLikesLoading = false
    private var hasMoreLikes = true
    private lateinit var loadMoreContainerLikes: View
    private lateinit var emptyContainerLikes: View

    // 当前选中的个人资料Tab
    private enum class ProfileTab { WORKS, RECOMMEND, COLLECTION, LIKES }
    private var currentProfileTab: ProfileTab = ProfileTab.WORKS

    // WebSocket管理器
    private var webSocketManager: com.tiktok.android_app.network.WebSocketClientManager? = null

    // 左右触摸区域
    private lateinit var leftTouchArea: View
    private lateinit var rightTouchArea: View

    // 手势检测器
    private enum class MainTab { HOME, MALL, MESSAGES, PROFILE }
    private var currentTab: MainTab = MainTab.HOME

    // 2倍速播放相关状态和变量
    private enum class SpeedState {
        NORMAL,          // 正常播放
        SPEED_PENDING,   // 2倍速待确认（长按中）
        SPEED_LOCKED     // 2倍速锁定
    }
    private var speedState: SpeedState = SpeedState.NORMAL

    // 触摸检测相关变量
    private var isLongPressing = false
    private var longPressStartTime = 0L
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var lastDeltaY = 0f
    private var isInLeftSide = false
    private var isInRightSide = false
    private var isInVideoArea = false
    private val DOUBLE_TAP_TIMEOUT = 300L // 双击超时时间300ms
    private val SIDE_AREA_WIDTH_RATIO = 0.3f // 两侧区域占屏幕宽度的比例（增大到30%）
    private val LONG_PRESS_DELAY = 800L // 长按延迟时间0.8秒
    private var longPressPending = false // 是否有待处理的长按事件
    private val longPressHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val longPressRunnable = Runnable {
        if (longPressPending) {
            isLongPressing = true
            onLongPressDetected()
        }
    }

    // 双击检测相关
    private var lastTapTime = 0L
    private var tapCount = 0
    private var pendingSingleTap = false
    private var lastTapX = 0f
    private var lastTapY = 0f

    // 底部导航栏覆盖层
    private lateinit var speedHintOverlay: TextView
    private lateinit var speedHintContainer: FrameLayout
    private lateinit var bottomNavOverlay: TextView

    // 返回键退出相关变量
    private var backPressedTime: Long = 0
    private val backPressHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val exitConfirmDelay = 2000L // 2秒内再次按返回键退出
    
    // ViewPager2内部RecyclerView引用
    private lateinit var viewPagerRecyclerView: RecyclerView
    
    // 当前播放位置
    private var currentPosition = 0

    // 定时更新视频数据
    private val statsUpdateHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var statsUpdateRunnable: Runnable? = null
    private val STATS_UPDATE_INTERVAL = 5000L // 5秒

    private val commentSheetShiftInterpolator by lazy { DecelerateInterpolator() }
    private val commentSheetShiftDuration = 220L
    // 减小评论弹窗占屏高度比例，避免弹出时视频被缩得过小导致大面积黑色背景
    private val commentSheetHeightFraction = 0.5f
    private val commentVideoMinScale = 1f - commentSheetHeightFraction
    private var commentOffsetAnimator: ValueAnimator? = null
    private var currentCommentOffset = 0f
    
    // 顶部导航栏相关
    private lateinit var btnMenu: ImageView
    private lateinit var btnSearch: ImageView
    private lateinit var btnAddMessage: ImageView
    private lateinit var tabRecommend: TextView
    private lateinit var tabFollow: TextView
    private lateinit var tabShop: TextView
    private lateinit var tabHot: TextView
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        setContentView(R.layout.activity_main)

        // 初始化API客户端
        ApiClient.init(this)

        // 初始化API服务
        userApiService = ApiClient.createService(UserApiService::class.java)
        messagePageApiService = ApiClient.createService(MessagePageApiService::class.java)
        chatApiService = ApiClient.createService(ChatApiService::class.java)
        videoApiService = ApiClient.createService(VideoApiService::class.java)
        recommendApiService = ApiClient.createRecommendService(RecommendApiService::class.java)
        reportApiService = ApiClient.createService(ReportApiService::class.java)

        // 初始化行为上报器
        BehaviorReporter.initialize(this)

        // 确保有有效的token
        ensureValidToken()

        // 处理从分享消息进入视频的场景
        handleShareVideoIntent()

        // 初始化数据（传入savedInstanceState以判断是否为冷启动）
        initData(savedInstanceState)
        
        // 初始化UI
        initViews()
        
        // 设置适配器
        setupAdapter()
        
        // 设置顶部导航栏
        setupTopNavigation()
        
        // 设置底部导航栏
        setupBottomNavigation()

        // 初始化WebSocket连接（如果用户已登录）
        val currentUserId = getCurrentUserId()
        if (currentUserId != null && currentUserId != 0L) {
            android.util.Log.d(TAG, "Initializing WebSocket connection for user $currentUserId")
            initializeWebSocket(currentUserId)
        }

        // 在个人主页"添加朋友"按钮上设置跳转
        // 搜索好友页面为独立 Activity，点击后打开搜索好友页面
        try {
            val btnAddFriendInCard = findViewById<TextView>(R.id.btnAddFriendInCard)
            btnAddFriendInCard.setOnClickListener {
                val intent = Intent(this, AddFriendActivity::class.java)
                startActivity(intent)
            }
        } catch (e: Exception) {
            // 若找不到控件则记录日志，不阻塞主流程
            android.util.Log.w(TAG, "btnAddFriendInCard not found or failed to set listener", e)
        }

        // 初始化速度相关UI组件
        initSpeedUIComponents()

        // 确保默认启动为视频页的深色/透明状态栏样式
        applyDefaultDarkTheme()

        // 设置进度条
        setupProgressBar()

        // 初始化其他页面
        setupSocialPages()

        // 初始化手势检测器
        initGestureDetectors()

        // 如果带有登录成功显示名的 intent extra，则展示登录成功提示
        try {
            val loginName = intent.getStringExtra("login_success_display_name")
            if (!loginName.isNullOrEmpty()) {
                showLoginSuccessPill(loginName)
            }
        } catch (_: Exception) {}
    }
    
    
    /**
     * 设置透明状态栏（保持系统状态栏显示）
     */
    private fun setupFullScreen() {
        try {
            // 完全隐藏状态栏，让内容占满整个屏幕
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)

            // 设置状态栏为透明（虽然会被隐藏，但以防万一）
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
            }

            // 确保状态栏图标为白色（不设置LIGHT_STATUS_BAR，适用于深色/透明背景）
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            
            // 设置内容延伸到状态栏下方，但保持状态栏可见
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                // Android 11+：使用 WindowCompat 管理是否让内容延伸到系统栏（更可靠）
                try {
                    androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
                    window.insetsController?.let { controller ->
                        controller.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_DEFAULT
                    }
                } catch (e: Exception) {
                    // 回退到老方法（非常少见）
                    @Suppress("DEPRECATION")
                    window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                }
            } else {
                // Android 10及以下：仍使用传统方法让布局延伸到状态栏下方
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            }
            
            // 确保状态栏完全隐藏（防止被后续操作清除）
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)

            // 保持屏幕常亮
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            // 设置竖屏
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } catch (e: Exception) {
            // 如果设置失败，记录错误但不影响应用启动
            android.util.Log.e("MainActivity", "Failed to setup transparent status bar", e)
        }
    }
    
    /**
     * 初始化数据
     */
    private fun initData(savedInstanceState: Bundle?) {
        // 初始化视频缓存预加载管理器
        videoCachePreloadManager = VideoCachePreloadManager.getInstance(this)
        // 初始化视频缓存管理器
        videoCacheManager = VideoCacheManager.getInstance(this)
        // 初始化视频进度管理器
        videoProgressManager = VideoProgressManager.getInstance(this)
        
        // 如果是冷启动（savedInstanceState为null），清除所有视频进度
        // 这样重新打开app时，滑动到新视频时进度条会从头开始
        // 如果是热启动（从后台恢复），保留进度，用户可以继续观看
        if (savedInstanceState == null) {
            videoProgressManager.clearAllProgress()
            Log.d(TAG, "冷启动：已清除所有视频进度，所有视频将从头开始播放")
        } else {
            // 热启动：预加载所有视频进度到内存缓存
            videoProgressManager.preloadAllProgress()
            Log.d(TAG, "热启动：保留视频进度，用户可以继续观看")
        }
        
        // 测试评论数据生成
        testCommentData()
    }
    
    /**
     * 测试评论数据生成
     */
    private fun testCommentData() {
        val comments = MockDataGenerator.generateMockComments(1L)
        android.util.Log.d("MainActivity", "测试评论数据生成:")
        android.util.Log.d("MainActivity", "生成的评论数量: ${comments.size}")
        
        comments.forEachIndexed { index, comment ->
            android.util.Log.d("MainActivity", "评论 $index: ${comment.content}, 回复数量: ${comment.replies.size}")
            comment.replies.forEachIndexed { replyIndex, reply ->
                android.util.Log.d("MainActivity", "  回复 $replyIndex: ${reply.content}")
            }
        }
        
        // 测试视频进度缓存功能
        testVideoProgressCache()
    }
    
    /**
     * 测试视频进度缓存功能
     */
    private fun testVideoProgressCache() {
        Log.d(TAG, "开始测试视频进度缓存功能")
        
        // 获取进度统计信息
        val stats = videoProgressManager.getProgressStats()
        Log.d(TAG, "视频进度统计: $stats")
        
        // 获取所有已保存进度的视频ID
        val progressedVideoIds = videoProgressManager.getAllProgressedVideoIds()
        Log.d(TAG, "已保存进度的视频数量: ${progressedVideoIds.size}")
        
        if (progressedVideoIds.isNotEmpty()) {
            Log.d(TAG, "已保存进度的视频ID列表: $progressedVideoIds")
        }
    }
    
    /**
     * 初始化视图
     */
    private fun initViews() {
        homeContainer = findViewById(R.id.homeContainer)
        messagesContainer = findViewById(R.id.messagesContainer)
        profileContainer = findViewById(R.id.profileContainer)
        ivMainCover = findViewById(R.id.ivMainCover)
        videoViewPager = findViewById(R.id.videoViewPager)
        noVideoTipContainer = findViewById(R.id.noVideoTipContainer)
        noVideoTipText = findViewById(R.id.noVideoTipText)
        bottomNavigationView = findViewById(R.id.bottomNavigationView)
        videoProgressBar = findViewById(R.id.videoProgressBar)
        videoTimeDisplay = findViewById(R.id.videoTimeDisplay)
        // friends lists removed with friends page
        messagesRecyclerView = findViewById(R.id.recyclerMessages)
        // 绑定刚新增的关注用户故事容器
        messageStoriesContainer = findViewById(R.id.messageStoriesContainer)

        profileAvatarView = findViewById(R.id.profileAvatar)
        profileDisplayName = findViewById(R.id.profileDisplayName)
        profileDouyinId = findViewById(R.id.profileDouyinId)
        profileBio = findViewById(R.id.profileBio)
        profileFavoriteCount = findViewById(R.id.profileFavoriteCount)
        profileMutualFollowCount = findViewById(R.id.profileMutualFollowCount)
        profileFollowerCount = findViewById(R.id.profileFollowerCount)
        profileFollowingCount = findViewById(R.id.profileFollowingCount)
        profileStatsCard = findViewById(R.id.profileStatsCard)
        btnEditProfile = findViewById(R.id.btnEditProfile)
        profileSignature = findViewById(R.id.profileSignature)
        profileSignatureIcon = findViewById(R.id.profileSignatureIcon)
        profileTopicTag = findViewById(R.id.profileTopicTag)
        // btnCreateMemory和privateWorksItem已从布局中移除，不再初始化

        profileTopActionGroup = findViewById(R.id.profileTopActionGroup)

        // 初始化视频网格
        initVideoGrid()

        // 不再把整个 group 当作退出入口，改为给扫一扫绑定监听器
        try {
            val btnScan = findViewById<android.view.View?>(R.id.btnScan)
            btnScan?.setOnClickListener {
                try {
                    val intent = Intent(this, ScanQrActivity::class.java)
                    startActivity(intent)
                } catch (e: Exception) {
                    showToast("无法打开扫一扫")
                }
            }
        } catch (_: Exception) {}

        // 创作者中心按钮点击事件
        try {
            val btnCreatorCenter = findViewById<android.view.View?>(R.id.btnCreatorCenter)
            btnCreatorCenter?.setOnClickListener {
                try {
                    val intent = Intent(this, CreatorCenterActivity::class.java)
                    startActivity(intent)
                } catch (e: Exception) {
                    showToast("无法打开创作者中心")
                }
            }
        } catch (_: Exception) {}

        // 底部网格创作者中心按钮点击事件
        try {
            val btnCreatorCenterBottom = findViewById<android.view.View?>(R.id.btnCreatorCenterBottom)
            btnCreatorCenterBottom?.setOnClickListener {
                try {
                    val intent = Intent(this, CreatorCenterActivity::class.java)
                    startActivity(intent)
                } catch (e: Exception) {
                    showToast("无法打开创作者中心")
                }
            }
        } catch (_: Exception) {}

        // 我的二维码按钮点击事件
        try {
            val btnMyQrCode = findViewById<android.view.View?>(R.id.btnMyQrCode)
            btnMyQrCode?.setOnClickListener {
                showMyQrCodeDialog()
            }
        } catch (_: Exception) {}

        // 我的优惠券按钮点击事件
        try {
            val btnMyCoupons = findViewById<android.view.View?>(R.id.btnMyCoupons)
            btnMyCoupons?.setOnClickListener {
                try {
                    val intent = Intent(this, CouponActivity::class.java)
                    startActivity(intent)
                } catch (e: Exception) {
                    showToast("无法打开我的优惠券")
                }
            }
        } catch (_: Exception) {}

        // 顶部左上更换封面按钮，跳转到更换封面页面
        try {
            btnChangeCoverTopLeft = findViewById(R.id.btnChangeCoverTopLeft)
            btnChangeCoverTopLeft.setOnClickListener {
                try {
                    val intent = Intent(this, ChangeCoverActivity::class.java)
                    startActivityForResult(intent, REQUEST_CODE_EDIT_PROFILE)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to start ChangeCoverActivity", e)
                }
            }
        } catch (e: Exception) {
            // 若布局中不存在该按钮则静默忽略
            Log.d(TAG, "btnChangeCoverTopLeft not found in layout")
        }

        // 设置统计卡片点击事件 - 刷新用户数据
        profileStatsCard.setOnClickListener {
            refreshProfileData()
        }

        // 初始化触摸区域
        leftTouchArea = findViewById(R.id.leftTouchArea)
        rightTouchArea = findViewById(R.id.rightTouchArea)

        // 初始化顶部导航栏视图
        btnMenu = findViewById(R.id.btnMenu)
        btnSearch = findViewById(R.id.btnSearch)
        btnAddMessage = findViewById(R.id.btnAddMessage)
        tabRecommend = findViewById(R.id.tabRecommend)
        tabFollow = findViewById(R.id.tabFollow)
        tabShop = findViewById(R.id.tabShop)
        tabHot = findViewById(R.id.tabHot)

        // 初始化个人资料页面的菜单按钮点击事件
        initProfileMenuButton()

        // 确保顶部导航栏位置固定，不受系统栏影响
        try {
            val topNav = findViewById<View>(R.id.topNavigationBar)
            val density = resources.displayMetrics.density
            // 设置固定高度和padding，确保位置稳定
            val layoutParams = topNav.layoutParams
            layoutParams?.height = (48 * density).toInt() + (24 * density).toInt() + (4 * density).toInt() // marginTop + paddingTop + content height (paddingBottom已调整为4dp)
            topNav.layoutParams = layoutParams
            topNav.setPadding(topNav.paddingLeft, (24 * density).toInt(), topNav.paddingRight, (4 * density).toInt())
        } catch (_: Exception) {
            // 静默处理异常，确保应用正常运行
        }

        // 注册聊天状态更新广播接收器
        registerChatStatusUpdateReceiver()
    }

    /**
     * 注册聊天状态更新广播接收器
     */
    private fun registerChatStatusUpdateReceiver() {
        chatStatusUpdateReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
                when (intent?.action) {
                    "com.tiktok.CHAT_STATUS_UPDATE" -> {
                        // 收到聊天状态更新通知，刷新消息页面
                        android.util.Log.d(TAG, "Received chat status update broadcast, refreshing message page")
                        loadMessagePageData()
                    }
                    "com.tiktok.MESSAGES_READ_UPDATE" -> {
                        // 收到消息已读更新通知，立即更新对应消息线程的未读计数，然后刷新消息页面
                        val userId = intent.getLongExtra("userId", 0L)
                        val otherUserId = intent.getLongExtra("otherUserId", 0L)
                        val updatedCount = intent.getIntExtra("updatedCount", 0)
                        val messageIds = intent.getLongArrayExtra("messageIds") ?: longArrayOf()

                        android.util.Log.d(TAG, "Received messages read update broadcast: userId=$userId, otherUserId=$otherUserId, updatedCount=$updatedCount")

                        // 立即更新本地消息线程的未读计数
                        updateUnreadCountForThread(otherUserId, updatedCount)

                        // 然后刷新完整的消息页面数据
                        loadMessagePageData()
                    }
                }
            }
        }
        val intentFilter = android.content.IntentFilter().apply {
            addAction("com.tiktok.CHAT_STATUS_UPDATE")
            addAction("com.tiktok.MESSAGES_READ_UPDATE")
        }
        androidx.localbroadcastmanager.content.LocalBroadcastManager.getInstance(this)
            .registerReceiver(chatStatusUpdateReceiver, intentFilter)
    }

    /**
     * 初始化个人资料页面的菜单按钮点击事件
     */
    private fun initProfileMenuButton() {
        try {
            val btnMenuHeader = findViewById<android.widget.ImageButton?>(R.id.btnMenuHeader)
            val profileSideMenuContainer = findViewById<android.widget.FrameLayout?>(R.id.profileSideMenuContainer)
            val profileSideMenuPanel = findViewById<android.view.View?>(R.id.profileSideMenuPanel)
            val profileSideMenuScrim = findViewById<android.view.View?>(R.id.profileSideMenuScrim)
            btnMenuHeader?.setOnClickListener {
                try {
                    // show overlay
                    profileSideMenuContainer?.visibility = android.view.View.VISIBLE
                    profileSideMenuScrim?.animate()?.alpha(1f)?.setDuration(220)?.start()
                    profileSideMenuPanel?.animate()?.translationX(0f)?.setDuration(280)?.start()

                    // slide page and bottom nav left by panel width. Use measured width if available,
                    // otherwise fall back to the panel dp value so first-open works.
                    try {
                        val density = resources.displayMetrics.density
                        val fallbackPx = (300 * density)
                        val panelWidthPx = profileSideMenuPanel?.width?.takeIf { it > 0 }?.toFloat() ?: fallbackPx

                        val bottomNav = findViewById<android.view.View>(R.id.bottomNavigationView)
                        val pageContainer = findViewById<android.view.View>(R.id.pageContainer)

                        bottomNav?.animate()?.translationX(-panelWidthPx)?.setDuration(280)?.start()
                        pageContainer?.animate()?.translationX(-panelWidthPx)?.setDuration(280)?.start()
                    } catch (_: Exception) {}
                } catch (_: Exception) {}
            }
            val hideMenu = {
                try {
                    profileSideMenuScrim?.animate()?.alpha(0f)?.setDuration(180)?.start()
                    // slide page and bottom nav back to original position
                    try {
                        val bottomNav = findViewById<android.view.View>(R.id.bottomNavigationView)
                        val pageContainer = findViewById<android.view.View>(R.id.pageContainer)
                        bottomNav?.animate()?.translationX(0f)?.setDuration(220)?.start()
                        pageContainer?.animate()?.translationX(0f)?.setDuration(220)?.start()
                    } catch (_: Exception) {}
                    val targetX = profileSideMenuPanel?.width?.toFloat() ?: (300 * resources.displayMetrics.density)
                    profileSideMenuPanel?.animate()?.translationX(targetX)?.setDuration(220)?.withEndAction {
                        profileSideMenuContainer?.visibility = android.view.View.GONE
                    }?.start()
                } catch (_: Exception) {}
            }
            profileSideMenuScrim?.setOnClickListener { hideMenu() }
        } catch (e: Exception) {}
    }

    /**
     * 刷新用户资料数据
     */
    private fun refreshProfileData() {
        // 调用API重新加载用户资料
        loadUserProfileFromApi()

        // 重新加载视频列表
        loadMyVideos(refresh = true)

        // 顶部导航栏位置固定，不响应系统栏变化以保持一致性

        // Font is applied via res/font in XML; no asset loading required here
    }

    /**
     * 初始化视频网格
     */
    private fun initVideoGrid() {
        try {
            // 获取作品面板的RecyclerView
            videoGridRecyclerView = findViewById(R.id.videoGridRecyclerView)
            loadMoreContainerWorks = findViewById(R.id.loadMoreContainerWorks)
            emptyContainerWorks = findViewById(R.id.emptyContainerWorks)

            // 获取推荐面板的RecyclerView
            recommendRecyclerView = findViewById(R.id.recommendRecyclerView)
            loadMoreContainerRecommend = findViewById(R.id.loadMoreContainerRecommend)
            emptyContainerRecommend = findViewById(R.id.emptyContainerRecommend)

            // 获取收藏面板的RecyclerView
            collectionRecyclerView = findViewById(R.id.collectionRecyclerView)
            loadMoreContainerCollection = findViewById(R.id.loadMoreContainerCollection)
            emptyContainerCollection = findViewById(R.id.emptyContainerCollection)

            // 获取喜欢面板的RecyclerView
            likesRecyclerView = findViewById(R.id.likesRecyclerView)
            loadMoreContainerLikes = findViewById(R.id.loadMoreContainerLikes)
            emptyContainerLikes = findViewById(R.id.emptyContainerLikes)

            // 设置GridLayoutManager (3列)
            val gridLayoutManagerWorks = GridLayoutManager(this, 3)
            val gridLayoutManagerRecommend = GridLayoutManager(this, 3)
            val gridLayoutManagerCollection = GridLayoutManager(this, 3)
            val gridLayoutManagerLikes = GridLayoutManager(this, 3)

            videoGridRecyclerView.layoutManager = gridLayoutManagerWorks
            recommendRecyclerView.layoutManager = gridLayoutManagerRecommend
            collectionRecyclerView.layoutManager = gridLayoutManagerCollection
            likesRecyclerView.layoutManager = gridLayoutManagerLikes

            // 移除网格间距
            videoGridRecyclerView.setPadding(0, 0, 0, 0)
            videoGridRecyclerView.clipToPadding = false
            recommendRecyclerView.setPadding(0, 0, 0, 0)
            recommendRecyclerView.clipToPadding = false
            collectionRecyclerView.setPadding(0, 0, 0, 0)
            collectionRecyclerView.clipToPadding = false
            likesRecyclerView.setPadding(0, 0, 0, 0)
            likesRecyclerView.clipToPadding = false

            // 初始化Adapter - 作品（显示更多按钮）
            videoGridAdapter = VideoGridAdapter(
                onVideoClick = { video ->
                    // 点击作品Tab中的视频
                    val videos = videoGridAdapter.getVideos()
                    val position = videos.indexOfFirst { it.videoId == video.videoId }
                    if (position >= 0) {
                        openVideoPlayActivity(videos, position, true)
                    }
                    Log.d(TAG, "Video clicked: ${video.videoId}")
                },
                onVideoLongClick = { video ->
                    // 长按作品Tab中的视频，显示删除确认
                    deleteVideoFromGrid(video)
                    Log.d(TAG, "Video long clicked: ${video.videoId}")
                }
            )
            videoGridRecyclerView.adapter = videoGridAdapter

            // 初始化Adapter - 推荐（审核tab，支持点击播放和长按删除）
            recommendAdapter = VideoGridAdapter(
                onVideoClick = { video ->
                    val videos = recommendAdapter.getVideos()
                    val position = videos.indexOfFirst { it.videoId == video.videoId }
                    if (position >= 0) {
                        openVideoPlayActivity(videos, position, false)
                    }
                    Log.d(TAG, "Recommend video clicked: ${video.videoId}")
                },
                onVideoLongClick = { video ->
                    deleteAuditVideoFromGrid(video)
                }
            )
            recommendRecyclerView.adapter = recommendAdapter

            // 初始化Adapter - 收藏（不显示更多按钮，但启用点赞评论收藏功能）
            collectionAdapter = VideoGridAdapter(
                onVideoClick = { video ->
                    val videos = collectionAdapter.getVideos()
                    val position = videos.indexOfFirst { it.videoId == video.videoId }
                    if (position >= 0) {
                        openVideoPlayActivity(videos, position, false)
                    }
                    Log.d(TAG, "Collection video clicked: ${video.videoId}")
                },
                onVideoLongClick = null
            )
            collectionRecyclerView.adapter = collectionAdapter

            // 初始化Adapter - 喜欢（不显示更多按钮，但启用点赞评论收藏功能）
            likesAdapter = VideoGridAdapter(
                onVideoClick = { video ->
                    val videos = likesAdapter.getVideos()
                    val position = videos.indexOfFirst { it.videoId == video.videoId }
                    if (position >= 0) {
                        openVideoPlayActivity(videos, position, false)
                    }
                    Log.d(TAG, "Likes video clicked: ${video.videoId}")
                },
                onVideoLongClick = null
            )
            likesRecyclerView.adapter = likesAdapter

            // 设置滚动监听器 - 作品
            videoGridRecyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)
                    val lastVisiblePosition = gridLayoutManagerWorks.findLastVisibleItemPosition()
                    val totalItemCount = gridLayoutManagerWorks.itemCount
                    if (lastVisiblePosition >= totalItemCount - 6 && !isVideoGridLoading && hasMoreVideos) {
                        loadMyVideos(refresh = false)
                    }
                }
            })

            // 设置滚动监听器 - 推荐
            recommendRecyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)
                    val lastVisiblePosition = gridLayoutManagerRecommend.findLastVisibleItemPosition()
                    val totalItemCount = gridLayoutManagerRecommend.itemCount
                    if (lastVisiblePosition >= totalItemCount - 6 && !isRecommendLoading && hasMoreRecommend) {
                        loadRecommendVideos(refresh = false)
                    }
                }
            })

            // 设置滚动监听器 - 收藏
            collectionRecyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)
                    val lastVisiblePosition = gridLayoutManagerCollection.findLastVisibleItemPosition()
                    val totalItemCount = gridLayoutManagerCollection.itemCount
                    if (lastVisiblePosition >= totalItemCount - 6 && !isCollectionLoading && hasMoreCollection) {
                        loadCollectionVideos(refresh = false)
                    }
                }
            })

            // 设置滚动监听器 - 喜欢
            likesRecyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)
                    val lastVisiblePosition = gridLayoutManagerLikes.findLastVisibleItemPosition()
                    val totalItemCount = gridLayoutManagerLikes.itemCount
                    if (lastVisiblePosition >= totalItemCount - 6 && !isLikesLoading && hasMoreLikes) {
                        loadLikedVideos(refresh = false)
                    }
                }
            })

            // 设置Tab点击事件
            setupProfileTabs()

            // 首次加载视频
            loadMyVideos(refresh = true)

        } catch (e: Exception) {
            Log.e(TAG, "Failed to init video grid", e)
        }
    }

    /**
     * 设置个人资料页Tab切换
     */
    private fun setupProfileTabs() {
        val tabWorks = findViewById<TextView>(R.id.tabWorks)
        val tabRecommend = findViewById<TextView>(R.id.tabRecommendProfile)
        val tabCollection = findViewById<TextView>(R.id.tabCollection)
        val tabLikes = findViewById<TextView>(R.id.tabLikes)

        val clickListener = View.OnClickListener { view ->
            when (view.id) {
                R.id.tabWorks -> switchToTab(ProfileTab.WORKS)
                R.id.tabRecommendProfile -> switchToTab(ProfileTab.RECOMMEND)
                R.id.tabCollection -> switchToTab(ProfileTab.COLLECTION)
                R.id.tabLikes -> switchToTab(ProfileTab.LIKES)
            }
        }

        tabWorks.setOnClickListener(clickListener)
        tabRecommend.setOnClickListener(clickListener)
        tabCollection.setOnClickListener(clickListener)
        tabLikes.setOnClickListener(clickListener)
    }

    /**
     * 显示Tab加载动画
     * @param tab 目标Tab
     * @param autoStopDuration 自动停止动画的时长（毫秒），0表示不自动停止
     */
    private fun showTabLoadingAnimation(tab: TextView, autoStopDuration: Long = 0) {
        // 检查是否已经有加载动画在运行
        if (tab.getTag(R.id.tabWorks) != null) return // 已有动画在运行

        val originalText = tab.text.toString()
        // 保存原始文本
        tab.tag = originalText
        // 记录动画开始时间
        tab.setTag(R.id.tabWorks, System.currentTimeMillis())

        // 获取Tab的位置信息
        val location = IntArray(2)
        tab.getLocationOnScreen(location)
        val tabLeft = location[0]
        val tabTop = location[1]
        val tabWidth = tab.width
        val tabHeight = tab.height

        // 隐藏原始文本
        tab.text = ""
        
        // 创建旋转的ProgressBar
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleSmall).apply {
            indeterminateTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.white))
            tag = "tab_loading_${tab.id}"
        }
        
        // 计算居中位置 - 使用绝对定位
        val displayMetrics = resources.displayMetrics
        val params = android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            // 居中显示在Tab的正上方（文本上方）
            gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL
        }
        
        // 找到最顶层的 DecorView
        val decorView = window.decorView as android.view.ViewGroup
        val contentView = decorView.findViewById<android.view.ViewGroup>(android.R.id.content)
        
        // 创建一个 FrameLayout 覆盖在 Tab 区域上方
        val overlayLayout = android.widget.FrameLayout(this).apply {
            layoutParams = android.widget.FrameLayout.LayoutParams(
                tabWidth,
                tabHeight
            ).apply {
                leftMargin = tabLeft
                topMargin = tabTop
            }
            setTag("tab_loading_overlay")
        }
        
        // 将 ProgressBar 添加到 overlay 中心，添加底部间距让它往下一点
        val progressBarParams = android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            topMargin = 45 // 往下偏移10dp
        }
        
        overlayLayout.addView(progressBar, progressBarParams)
        contentView.addView(overlayLayout)
        
        // 将原始TextView设为不可见
        tab.visibility = android.view.View.INVISIBLE
        
        // 启动旋转动画
        val rotateAnimation = android.view.animation.AnimationUtils.loadAnimation(this, R.anim.rotate_loading)
        rotateAnimation.setAnimationListener(object : android.view.animation.Animation.AnimationListener {
            override fun onAnimationStart(animation: android.view.animation.Animation?) {}
            override fun onAnimationRepeat(animation: android.view.animation.Animation?) {}
            override fun onAnimationEnd(animation: android.view.animation.Animation?) {
                // 动画结束后自动停止
                stopTabLoadingAnimation(tab)
            }
        })
        progressBar.startAnimation(rotateAnimation)

        // 如果设置了自动停止时长，则自动停止（作为备用机制）
        if (autoStopDuration > 0) {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                stopTabLoadingAnimation(tab)
            }, autoStopDuration)
        }
    }

    /**
     * 停止Tab加载动画
     */
    private fun stopTabLoadingAnimation(tab: TextView) {
        // 检查动画是否已经持续了至少1秒
        val startTime = tab.getTag(R.id.tabWorks) as? Long
        val elapsed = startTime?.let { System.currentTimeMillis() - it } ?: 0
        
        if (elapsed < 1000) {
            // 动画时间不足1秒，延迟停止
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                stopTabLoadingAnimation(tab)
            }, 1000 - elapsed)
            return
        }

        // 移除Overlay布局
        val decorView = window.decorView as android.view.ViewGroup
        val contentView = decorView.findViewById<android.view.ViewGroup>(android.R.id.content)
        val overlayView = contentView.findViewWithTag<android.view.View>("tab_loading_overlay")
        overlayView?.let {
            // 停止ProgressBar的动画
            for (i in 0 until (it as android.view.ViewGroup).childCount) {
                val child = it.getChildAt(i)
                if (child is ProgressBar) {
                    child.clearAnimation()
                }
            }
            contentView.removeView(it)
        }

        // 恢复原始文本和可见性
        val originalText = tab.tag as? String
        if (!originalText.isNullOrEmpty()) {
            tab.text = originalText
        }
        tab.visibility = android.view.View.VISIBLE
        
        // 清除标记（必须同时清除默认tag和R.id.tabWorks的tag）
        tab.tag = null
        tab.setTag(R.id.tabWorks, null)
    }

    /**
     * 停止所有Tab的加载动画
     */
    private fun stopAllTabLoadingAnimations() {
        val tabWorks = findViewById<TextView>(R.id.tabWorks)
        val tabRecommend = findViewById<TextView>(R.id.tabRecommendProfile)
        val tabCollection = findViewById<TextView>(R.id.tabCollection)
        val tabLikes = findViewById<TextView>(R.id.tabLikes)
        stopTabLoadingAnimation(tabWorks)
        stopTabLoadingAnimation(tabRecommend)
        stopTabLoadingAnimation(tabCollection)
        stopTabLoadingAnimation(tabLikes)
    }

    /**
     * 切换到指定Tab
     */
    private fun switchToTab(tab: ProfileTab) {
        // 切换Tab前先停止所有Tab的加载动画，避免动画状态残留
        stopAllTabLoadingAnimations()
        
        val tabWorks = findViewById<TextView>(R.id.tabWorks)
        val tabRecommend = findViewById<TextView>(R.id.tabRecommendProfile)
        val tabCollection = findViewById<TextView>(R.id.tabCollection)
        val tabLikes = findViewById<TextView>(R.id.tabLikes)

        val panelWorks = findViewById<View>(R.id.panelWorks)
        val panelRecommend = findViewById<View>(R.id.panelRecommend)
        val panelCollection = findViewById<View>(R.id.panelCollection)
        val panelLikes = findViewById<View>(R.id.panelLikes)

        // 如果点击的是当前tab，仍然刷新数据，显示1秒的加载动画（替换文本）
        if (currentProfileTab == tab) {
            when (tab) {
                ProfileTab.WORKS -> {
                    showTabLoadingAnimation(tabWorks, autoStopDuration = 1000)
                    loadMyVideos(refresh = true)
                }
                ProfileTab.RECOMMEND -> {
                    showTabLoadingAnimation(tabRecommend, autoStopDuration = 1000)
                    loadRecommendVideos(refresh = true)
                }
                ProfileTab.COLLECTION -> {
                    showTabLoadingAnimation(tabCollection, autoStopDuration = 1000)
                    loadCollectionVideos(refresh = true)
                }
                ProfileTab.LIKES -> {
                    showTabLoadingAnimation(tabLikes, autoStopDuration = 1000)
                    loadLikedVideos(refresh = true)
                }
            }
            return
        }

        // 计算切换方向：索引越大越靠右
        val currentIndex = currentProfileTab.ordinal
        val targetIndex = tab.ordinal
        // 从左往右切换(点击右侧tab)用slide_in_right，从右往左切换(点击左侧tab)用slide_in_left
        val slideInAnim = if (targetIndex > currentIndex) {
            R.anim.slide_in_right
        } else {
            R.anim.slide_in_left
        }

        // 更新Tab颜色
        tabWorks.setTextColor(getColor(R.color.gray_light))
        tabRecommend.setTextColor(getColor(R.color.gray_light))
        tabCollection.setTextColor(getColor(R.color.gray_light))
        tabLikes.setTextColor(getColor(R.color.gray_light))
        tabWorks.setTypeface(null, Typeface.NORMAL)
        tabRecommend.setTypeface(null, Typeface.NORMAL)
        tabCollection.setTypeface(null, Typeface.NORMAL)
        tabLikes.setTypeface(null, Typeface.NORMAL)

        // 隐藏所有面板
        panelWorks.visibility = View.GONE
        panelRecommend.visibility = View.GONE
        panelCollection.visibility = View.GONE
        panelLikes.visibility = View.GONE

        // 显示选中的面板并加载数据
        when (tab) {
            ProfileTab.WORKS -> {
                tabWorks.setTextColor(getColor(R.color.white))
                tabWorks.setTypeface(null, Typeface.BOLD)
                panelWorks.visibility = View.VISIBLE
                panelWorks.startAnimation(AnimationUtils.loadAnimation(this, slideInAnim))
                // 每次点击标签都刷新数据
                loadMyVideos(refresh = true)
            }
            ProfileTab.RECOMMEND -> {
                tabRecommend.setTextColor(getColor(R.color.white))
                tabRecommend.setTypeface(null, Typeface.BOLD)
                panelRecommend.visibility = View.VISIBLE
                panelRecommend.startAnimation(AnimationUtils.loadAnimation(this, slideInAnim))
                // 每次点击标签都刷新数据
                loadRecommendVideos(refresh = true)
            }
            ProfileTab.COLLECTION -> {
                tabCollection.setTextColor(getColor(R.color.white))
                tabCollection.setTypeface(null, Typeface.BOLD)
                panelCollection.visibility = View.VISIBLE
                panelCollection.startAnimation(AnimationUtils.loadAnimation(this, slideInAnim))
                // 每次点击标签都刷新数据
                loadCollectionVideos(refresh = true)
            }
            ProfileTab.LIKES -> {
                tabLikes.setTextColor(getColor(R.color.white))
                tabLikes.setTypeface(null, Typeface.BOLD)
                panelLikes.visibility = View.VISIBLE
                panelLikes.startAnimation(AnimationUtils.loadAnimation(this, slideInAnim))
                // 每次点击标签都刷新数据
                loadLikedVideos(refresh = true)
            }
        }

        currentProfileTab = tab
    }

    /**
     * 加载我的视频列表
     */
    private fun loadMyVideos(refresh: Boolean) {
        if (isVideoGridLoading) return

        if (refresh) {
            videoGridPage = 1
            hasMoreVideos = true
        }

        isVideoGridLoading = true

        // 显示加载指示器（如果是加载更多）
        if (!refresh) {
            loadMoreContainerWorks.visibility = View.VISIBLE
        }

        lifecycleScope.launch {
            try {
                // 获取作品视频列表（已审核通过且未删除的视频）
                val response = videoApiService.getWorksVideos(videoGridPage, videoGridPageSize)

                if (response.isSuccessful) {
                    val apiResponse = response.body()
                    if (apiResponse?.code == 200 && apiResponse.data != null) {
                        val videoListResponse = apiResponse.data

                        if (refresh) {
                            videoGridAdapter.setVideos(videoListResponse.videos)
                        } else {
                            videoGridAdapter.addVideos(videoListResponse.videos)
                        }
                        hasMoreVideos = videoListResponse.hasMore

                        // 更新页码
                        if (hasMoreVideos) {
                            videoGridPage++
                        }

                        // 更新空状态显示
                        if (videoGridAdapter.itemCount == 0) {
                            emptyContainerWorks.visibility = View.VISIBLE
                            videoGridRecyclerView.visibility = View.GONE
                        } else {
                            emptyContainerWorks.visibility = View.GONE
                            videoGridRecyclerView.visibility = View.VISIBLE
                        }

                        Log.d(TAG, "Loaded ${videoListResponse.videos.size} videos, hasMore: $hasMoreVideos")
                    } else {
                        Log.e(TAG, "API error: ${apiResponse?.message}")
                    }
                } else {
                    Log.e(TAG, "API request failed: ${response.code()}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load videos", e)
            } finally {
                isVideoGridLoading = false
                loadMoreContainerWorks.visibility = View.GONE
                // 停止Tab加载动画
                val tabWorks = findViewById<TextView>(R.id.tabWorks)
                stopTabLoadingAnimation(tabWorks)
            }
        }
    }

    /**
     * 加载推荐视频列表
     */
    private fun loadRecommendVideos(refresh: Boolean) {
        if (isRecommendLoading) return

        if (refresh) {
            recommendPage = 1
            hasMoreRecommend = true
        }

        isRecommendLoading = true

        if (!refresh) {
            loadMoreContainerRecommend.visibility = View.VISIBLE
        }

        lifecycleScope.launch {
            try {
                // 获取审核视频列表（待审核或审核被拒绝的视频）
                val response = videoApiService.getAuditVideos(recommendPage, videoGridPageSize)

                if (response.isSuccessful) {
                    val apiResponse = response.body()
                    if (apiResponse?.code == 200 && apiResponse.data != null) {
                        val videoListResponse = apiResponse.data

                        if (refresh) {
                            recommendAdapter.setVideos(videoListResponse.videos)
                        } else {
                            recommendAdapter.addVideos(videoListResponse.videos)
                        }
                        hasMoreRecommend = videoListResponse.hasMore

                        if (hasMoreRecommend) {
                            recommendPage++
                        }

                        if (recommendAdapter.itemCount == 0) {
                            emptyContainerRecommend.visibility = View.VISIBLE
                            recommendRecyclerView.visibility = View.GONE
                        } else {
                            emptyContainerRecommend.visibility = View.GONE
                            recommendRecyclerView.visibility = View.VISIBLE
                        }

                        Log.d(TAG, "Loaded audit ${videoListResponse.videos.size} videos")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load audit videos", e)
            } finally {
                isRecommendLoading = false
                loadMoreContainerRecommend.visibility = View.GONE
                // 停止Tab加载动画
                val tabRecommend = findViewById<TextView>(R.id.tabRecommendProfile)
                stopTabLoadingAnimation(tabRecommend)
            }
        }
    }

    /**
     * 加载收藏视频列表
     */
    private fun loadCollectionVideos(refresh: Boolean) {
        if (isCollectionLoading) return

        if (refresh) {
            collectionPage = 1
            hasMoreCollection = true
        }

        isCollectionLoading = true

        if (!refresh) {
            loadMoreContainerCollection.visibility = View.VISIBLE
        }

        lifecycleScope.launch {
            try {
                // 获取收藏视频列表
                val response = videoApiService.getCollectedVideos(collectionPage, videoGridPageSize)

                if (response.isSuccessful) {
                    val apiResponse = response.body()
                    if (apiResponse?.code == 200 && apiResponse.data != null) {
                        val videoListResponse = apiResponse.data

                        if (refresh) {
                            collectionAdapter.setVideos(videoListResponse.videos)
                        } else {
                            collectionAdapter.addVideos(videoListResponse.videos)
                        }
                        hasMoreCollection = videoListResponse.hasMore

                        if (hasMoreCollection) {
                            collectionPage++
                        }

                        if (collectionAdapter.itemCount == 0) {
                            emptyContainerCollection.visibility = View.VISIBLE
                            collectionRecyclerView.visibility = View.GONE
                        } else {
                            emptyContainerCollection.visibility = View.GONE
                            collectionRecyclerView.visibility = View.VISIBLE
                        }

                        Log.d(TAG, "Loaded collection ${videoListResponse.videos.size} videos")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load collected videos", e)
            } finally {
                isCollectionLoading = false
                loadMoreContainerCollection.visibility = View.GONE
                // 停止Tab加载动画
                val tabCollection = findViewById<TextView>(R.id.tabCollection)
                stopTabLoadingAnimation(tabCollection)
            }
        }
    }

    /**
     * 加载喜欢视频列表
     */
    private fun loadLikedVideos(refresh: Boolean) {
        if (isLikesLoading) return

        if (refresh) {
            likesPage = 1
            hasMoreLikes = true
        }

        isLikesLoading = true

        if (!refresh) {
            loadMoreContainerLikes.visibility = View.VISIBLE
        }

        lifecycleScope.launch {
            try {
                // 获取点赞视频列表
                val response = videoApiService.getLikedVideos(likesPage, videoGridPageSize)

                if (response.isSuccessful) {
                    val apiResponse = response.body()
                    if (apiResponse?.code == 200 && apiResponse.data != null) {
                        val videoListResponse = apiResponse.data

                        if (refresh) {
                            likesAdapter.setVideos(videoListResponse.videos)
                        } else {
                            likesAdapter.addVideos(videoListResponse.videos)
                        }
                        hasMoreLikes = videoListResponse.hasMore

                        if (hasMoreLikes) {
                            likesPage++
                        }

                        if (likesAdapter.itemCount == 0) {
                            emptyContainerLikes.visibility = View.VISIBLE
                            likesRecyclerView.visibility = View.GONE
                        } else {
                            emptyContainerLikes.visibility = View.GONE
                            likesRecyclerView.visibility = View.VISIBLE
                        }

                        Log.d(TAG, "Loaded likes ${videoListResponse.videos.size} videos")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load liked videos", e)
            } finally {
                isLikesLoading = false
                loadMoreContainerLikes.visibility = View.GONE
                // 停止Tab加载动画
                val tabLikes = findViewById<TextView>(R.id.tabLikes)
                stopTabLoadingAnimation(tabLikes)
            }
        }
    }

    /**
     * 初始化触摸监听器
     */
    private fun initGestureDetectors() {
        // 自定义触摸处理逻辑
        val touchHandler = object {
            fun handleTouch(view: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        handleTouchDown(event, view)
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        // 如果有移动，取消长按延迟触发
                        longPressPending = false
                        longPressHandler.removeCallbacks(longPressRunnable)

                        if (isLongPressing) {
                            handleLongPressScroll(event)
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        // 取消可能的长按延迟触发
                        longPressPending = false
                        longPressHandler.removeCallbacks(longPressRunnable)

                        val currentTime = System.currentTimeMillis()
                        val pressDuration = currentTime - longPressStartTime

                        Log.d(TAG, "ACTION_UP: pressDuration=${pressDuration}ms, isLongPressing=${isLongPressing}")

                        // 保存触摸位置用于双击爱心动画
                        lastTapX = event.x
                        lastTapY = event.y

                        // 保存长按状态和滑动距离
                        val wasLongPress = isLongPressing
                        val finalDeltaY = lastDeltaY

                        // 重置状态
                        isLongPressing = false
                        lastDeltaY = 0f

                        // 重置区域标志
                        isInLeftSide = false
                        isInRightSide = false
                        isInVideoArea = false

                        // 处理长按结束
                        Log.d(TAG, "Handling long press up")
                        handleLongPressUp(wasLongPress, finalDeltaY)

                        return true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        // 取消可能的长按延迟触发
                        longPressPending = false
                        longPressHandler.removeCallbacks(longPressRunnable)

                        val wasLongPress = isLongPressing
                        if (wasLongPress) {
                            val finalDeltaY = lastDeltaY
                            handleLongPressUp(wasLongPress, finalDeltaY)
                        }
                        // 重置状态
                        isLongPressing = false
                        lastDeltaY = 0f
                        return true
                    }
                }
                return false
            }
        }

        // 设置触摸监听器
        val leftTouchListener = View.OnTouchListener { v, event ->
            touchHandler.handleTouch(v, event)
        }

        val rightTouchListener = View.OnTouchListener { v, event ->
            touchHandler.handleTouch(v, event)
        }

        leftTouchArea.setOnTouchListener(leftTouchListener)
        rightTouchArea.setOnTouchListener(rightTouchListener)

        Log.d(TAG, "Touch handlers initialized")
    }

    /**
     * 处理触摸按下事件
     */
    private fun handleTouchDown(event: MotionEvent, view: View) {
        val currentTime = System.currentTimeMillis()
        touchStartX = event.x
        touchStartY = event.y
        longPressStartTime = currentTime
        lastDeltaY = 0f // 重置滑动距离

        // 记录触摸区域
        isInLeftSide = view.id == R.id.leftTouchArea
        isInRightSide = view.id == R.id.rightTouchArea

        // 延迟1.5秒后触发长按
        Log.d(TAG, "Starting long press timer (1.5s delay)")
        longPressPending = true
        longPressHandler.postDelayed(longPressRunnable, LONG_PRESS_DELAY)

        Log.d(TAG, "Touch down at (${event.x}, ${event.y}), area: ${if (isInLeftSide) "left" else "right"}")
    }



    /**
     * 处理可能的双击
     */
    private fun handlePotentialDoubleTap(currentTime: Long) {
        tapCount++

        if (tapCount == 1) {
            // 第一次点击，等待可能的第二次点击
            lastTapTime = currentTime
            pendingSingleTap = true

            // 启动双击超时定时器
            videoViewPager.postDelayed({
                if (pendingSingleTap && tapCount == 1) {
                    // 超时，执行单次点击
                    handleSingleTap()
                    resetTapState()
                }
            }, DOUBLE_TAP_TIMEOUT)

        } else if (tapCount == 2) {
            // 第二次点击，执行双击
            handleDoubleTap()
            resetTapState()
        }
    }

    /**
     * 重置点击状态
     */
    private fun resetTapState() {
        tapCount = 0
        pendingSingleTap = false
        lastTapTime = 0L
    }

    /**
     * 初始化2倍速播放相关UI组件
     */
    private fun initSpeedUIComponents() {
        // 创建速度提示覆盖层容器
        speedHintContainer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.BOTTOM
            }
            // 设置背景色为底部导航栏背景色
            background = android.graphics.drawable.ColorDrawable(ContextCompat.getColor(this@MainActivity, R.color.bottom_nav_background))
            visibility = View.GONE
        }

        // 创建速度提示文本
        speedHintOverlay = TextView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.CENTER
                setMargins(dpToPx(16), dpToPx(12), dpToPx(16), dpToPx(12))
            }
            setTextColor(android.graphics.Color.WHITE)
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            text = "下滑锁定2倍速"
        }

        speedHintContainer.addView(speedHintOverlay)

        // 将覆盖层添加到底部导航栏上方
        val rootView = findViewById<FrameLayout>(android.R.id.content)
        rootView.addView(speedHintContainer)

        // 设置覆盖层的位置（覆盖底部导航栏）
        speedHintContainer.post {
            val navHeight = bottomNavigationView.height
            val rootView = findViewById<FrameLayout>(android.R.id.content)
            val rootHeight = rootView.height
            val navLocation = IntArray(2)
            bottomNavigationView.getLocationInWindow(navLocation)

            (speedHintContainer.layoutParams as FrameLayout.LayoutParams).apply {
                height = navHeight
                bottomMargin = rootHeight - (navLocation[1] + navHeight)
            }
            speedHintContainer.requestLayout()
        }

        // 初始化底部导航栏覆盖层
        initBottomNavOverlay()
    }

    /**
     * 初始化底部导航栏覆盖层
     */
    private fun initBottomNavOverlay() {
        bottomNavOverlay = TextView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.BOTTOM
            }
            setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.bottom_nav_background))
            setTextColor(android.graphics.Color.WHITE)
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
            text = "2倍速播放中..."
            visibility = View.GONE
        }

        // 将覆盖层添加到根视图
        val rootView = findViewById<FrameLayout>(android.R.id.content)
        rootView.addView(bottomNavOverlay)

        // 设置覆盖层的位置（覆盖底部导航栏）
        bottomNavOverlay.post {
            val navHeight = bottomNavigationView.height
            (bottomNavOverlay.layoutParams as FrameLayout.LayoutParams).apply {
                height = navHeight
                bottomMargin = 0
            }
            bottomNavOverlay.requestLayout()
        }
    }

    /**
     * 显示速度提示覆盖层
     */
    private fun showSpeedHintOverlay(text: String) {
        if (!::speedHintOverlay.isInitialized) return

        speedHintOverlay.text = text
        speedHintContainer.visibility = View.VISIBLE
        speedHintContainer.alpha = 0f
        speedHintContainer.animate()
            .alpha(1f)
            .setDuration(200)
            .start()
    }

    /**
     * 隐藏速度提示覆盖层
     */
    private fun hideSpeedHintOverlay() {
        if (!::speedHintContainer.isInitialized) return

        speedHintContainer.animate()
            .alpha(0f)
            .setDuration(200)
            .withEndAction {
                speedHintContainer.visibility = View.GONE
            }
            .start()
    }

    /**
     * 显示底部导航栏覆盖层
     */
    private fun showBottomNavOverlay(text: String = "2倍速播放中...") {
        if (!::bottomNavOverlay.isInitialized) return

        bottomNavOverlay.text = text
        bottomNavOverlay.visibility = View.VISIBLE
        bottomNavOverlay.alpha = 0f
        bottomNavOverlay.animate()
            .alpha(1f)
            .setDuration(200)
            .start()
    }

    /**
     * 隐藏底部导航栏覆盖层
     */
    private fun hideBottomNavOverlay() {
        if (!::bottomNavOverlay.isInitialized) return

        bottomNavOverlay.animate()
            .alpha(0f)
            .setDuration(200)
            .withEndAction {
                bottomNavOverlay.visibility = View.GONE
            }
            .start()
    }

    /**
     * 隐藏视频中的图标
     */
    private fun hideVideoIcons() {
        getCurrentViewHolder()?.let { holder ->
            // 隐藏右侧交互区域
            holder.rightInteractionArea.animate()
                .alpha(0f)
                .setDuration(200)
                .withEndAction {
                    holder.rightInteractionArea.visibility = View.GONE
                }
                .start()

            // 隐藏用户信息区域
            holder.userInfoContainer.animate()
                .alpha(0f)
                .setDuration(200)
                .withEndAction {
                    holder.userInfoContainer.visibility = View.GONE
                }
                .start()
        }
    }

    /**
     * 显示视频中的图标
     */
    private fun showVideoIcons() {
        getCurrentViewHolder()?.let { holder ->
            // 显示右侧交互区域
            holder.rightInteractionArea.visibility = View.VISIBLE
            holder.rightInteractionArea.animate()
                .alpha(1f)
                .setDuration(200)
                .start()

            // 显示用户信息区域
            holder.userInfoContainer.visibility = View.VISIBLE
            holder.userInfoContainer.animate()
                .alpha(1f)
                .setDuration(200)
                .start()
        }
    }
    
    /**
     * 设置适配器
     */
    private fun setupAdapter() {
        // 优先使用推荐API获取真实视频数据
        loadRecommendFeedVideos()
    }
    
    /**
     * 从推荐API加载视频
     * 已登录用户：加载个性化推荐视频
     * 未登录用户：直接加载热门视频（随机推送），不进行任何行为上报
     */
    private fun loadRecommendFeedVideos() {
        // 如果当前已经在推荐Tab，且有推荐视频，直接切换
        if (currentFeedType == FeedType.RECOMMEND && recommendVideos.isNotEmpty()) {
            switchToFeedType(FeedType.RECOMMEND)
            return
        }

        // 设置当前Feed类型为推荐
        currentFeedType = FeedType.RECOMMEND

        lifecycleScope.launch {
            try {
                // 获取当前用户ID
                val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                val token = prefs.getString("user_token", null)
                val userId = if (token != null) {
                    try {
                        JwtUtils.getUserIdFromToken(token)
                    } catch (e: Exception) {
                        0L
                    }
                } else {
                    0L
                }

                // 未登录用户：也调用推荐API（后端会返回默认推荐内容）
                // 不进行行为上报，但仍然显示推荐标签页
                if (userId <= 0) {
                    android.util.Log.d(TAG, "User not logged in, calling recommend API with userId=0")
                }

                // 设置行为上报器的用户ID（仅登录用户）
                BehaviorReporter.setCurrentUser(userId)

                // 调用推荐API获取视频
                val response = recommendApiService.getRecommendVideos(
                    userId = userId,
                    page = 1,
                    pageSize = 10,
                    refresh = false
                )

                if (response.isSuccessful) {
                    val body = response.body()
                    if (body?.code == 200 && body.data != null && body.data.videos.isNotEmpty()) {
                        val videoList = body.data.videos.toMutableList()
                        // 保存分页状态
                        feedCurrentPage = 1
                        hasFeedMore = body.data.hasMore
                        isLoadingHotVideos = false
                        // 保存到推荐视频列表
                        recommendVideos.clear()
                        recommendVideos.addAll(videoList)
                        switchToFeedType(FeedType.RECOMMEND)
                        return@launch
                    }
                }

                // 推荐API失败或返回空数据，保持推荐标签页但显示空列表
                // 不再自动降级到热门视频
                android.util.Log.d(TAG, "Recommend API returned empty, staying on recommend tab")
                recommendVideos.clear()
                currentFeedType = FeedType.RECOMMEND
                // 确保推荐标签保持选中状态
                updateTopTabSelection(0)
                // 设置空适配器显示空状态
                setupAdapterWithVideosAndPlay(mutableListOf(), 0)
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to load recommend videos", e)
                // 发生异常时也保持推荐标签页
                recommendVideos.clear()
                currentFeedType = FeedType.RECOMMEND
                updateTopTabSelection(0)
                // 设置空适配器显示空状态
                setupAdapterWithVideosAndPlay(mutableListOf(), 0)
            }
        }
    }

    /**
     * 刷新推荐视频 - 清空当前视频列表并重新从API请求
     */
    private fun refreshRecommendVideos() {
        // 清空当前推荐视频列表
        recommendVideos.clear()
        // 重置分页状态
        feedCurrentPage = 1
        hasFeedMore = true

        // 获取用户ID
        val userId = getCurrentUserId() ?: 0L

        lifecycleScope.launch {
            try {
                // 调用推荐API获取视频，refresh = true 表示刷新
                val response = recommendApiService.getRecommendVideos(
                    userId = userId,
                    page = 1,
                    pageSize = 10,
                    refresh = true
                )

                if (response.isSuccessful) {
                    val body = response.body()
                    if (body?.code == 200 && body.data != null && body.data.videos.isNotEmpty()) {
                        val videoList = body.data.videos.toMutableList()
                        // 保存分页状态
                        feedCurrentPage = 1
                        hasFeedMore = body.data.hasMore
                        // 保存到推荐视频列表
                        recommendVideos.addAll(videoList)
                        // 切换到推荐Feed并播放
                        switchToFeedType(FeedType.RECOMMEND)
                    } else {
                        // 如果推荐API返回空数据，降级到热门视频
                        loadHotVideos()
                    }
                } else {
                    // 如果推荐API失败，降级到热门视频
                    loadHotVideos()
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to refresh recommend videos", e)
                // 降级到热门视频
                loadHotVideos()
            }
        }
    }
    
    /**
     * 加载热门视频（用于未登录用户或推荐API失败时的降级方案）
     * @param page 页码，默认为1
     * @return 是否成功加载视频
     */
    private fun loadHotVideos(page: Int = 1) {
        // 设置当前Feed类型为热门
        currentFeedType = FeedType.HOT

        lifecycleScope.launch {
            try {
                val response = recommendApiService.getHotVideos(page = page, pageSize = 10)

                if (response.isSuccessful) {
                    val body = response.body()
                    if (body?.code == 200 && body.data != null && body.data.videos.isNotEmpty()) {
                        val videoList = body.data.videos.toMutableList()
                        // 更新热门视频分页状态
                        hotCurrentPage = page
                        hasFeedMore = body.data.hasMore

                        // 根据是否为初始加载决定是设置还是追加视频
                        if (page == 1) {
                            // 保存到热点视频列表
                            hotVideos.clear()
                            hotVideos.addAll(videoList)
                            switchToFeedType(FeedType.HOT)
                        } else {
                            hotVideos.addAll(videoList)
                            tiktokAdapter.addVideos(videoList)
                            // 预加载前3条新视频
                            startVideoPreload(videoList.take(3).toMutableList())
                        }
                        return@launch
                    }
                }

                // 如果API失败，显示空列表
                if (page == 1) {
                    hotVideos.clear()
                    switchToFeedType(FeedType.HOT)
                }
                hasFeedMore = false
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to load hot videos", e)
                if (page == 1) {
                    hotVideos.clear()
                    switchToFeedType(FeedType.HOT)
                }
                hasFeedMore = false
            }
        }
    }

    /**
     * 加载更多热门视频（用于未登录用户的分页加载）
     */
    private fun loadMoreHotVideos() {
        if (isFeedLoadingMore || !hasFeedMore || !isLoadingHotVideos) return
        isFeedLoadingMore = true
        hotCurrentPage++

        lifecycleScope.launch {
            try {
                val response = recommendApiService.getHotVideos(page = hotCurrentPage, pageSize = 10)

                if (response.isSuccessful) {
                    val body = response.body()
                    if (body?.code == 200 && body.data != null && body.data.videos.isNotEmpty()) {
                        val newVideos = body.data.videos
                        // 添加到热点视频列表
                        hotVideos.addAll(newVideos)
                        tiktokAdapter.addVideos(newVideos)
                        hasFeedMore = body.data.hasMore
                        // 预加载前3条新视频
                        startVideoPreload(newVideos.take(3).toMutableList())
                        android.util.Log.d(TAG, "加载更多热门视频成功: ${newVideos.size}条, hasMore=$hasFeedMore")
                    } else {
                        hasFeedMore = false
                    }
                } else {
                    hasFeedMore = false
                    hotCurrentPage-- // 回滚页码
                }
                isFeedLoadingMore = false
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to load more hot videos", e)
                hotCurrentPage-- // 回滚页码
                isFeedLoadingMore = false
            }
        }
    }

    /**
     * 获取关注用户的视频（点击"关注"Tab时调用）
     * 需要用户已登录
     */
    private fun fetchFollowingVideos() {
        // 获取当前用户ID
        val currentUserId = getCurrentUserId() ?: 0L

        // 未登录用户提示
        if (currentUserId <= 0) {
            showToast("请先登录后查看关注")
            // 切换回推荐Tab
            updateTopTabSelection(0)
            currentFeedType = FeedType.RECOMMEND
            switchToFeedType(FeedType.RECOMMEND)
            return
        }

        // 如果当前已经在关注Tab，且有关注视频，直接切换
        if (currentFeedType == FeedType.FOLLOWING && followingVideos.isNotEmpty()) {
            switchToFeedType(FeedType.FOLLOWING)
            return
        }

        // 重置分页状态
        followingCurrentPage = 1
        isLoadingFollowingVideos = true
        hasFollowingMore = true

        lifecycleScope.launch {
            try {
                val response = recommendApiService.getFollowingVideos(
                    userId = currentUserId,
                    page = followingCurrentPage,
                    pageSize = 10
                )

                if (response.isSuccessful) {
                    val body = response.body()
                    when (body?.code) {
                        200 -> {
                            // 成功获取视频
                            if (body.data != null && body.data.videos.isNotEmpty()) {
                                val videoList = body.data.videos.toMutableList()
                                hasFollowingMore = body.data.hasMore
                                // 调试日志：打印第一个视频的作者信息
                                val firstVideo = videoList.firstOrNull()
                                android.util.Log.d(TAG, "关注视频数据: videoId=${firstVideo?.videoId}, author=${firstVideo?.author}, avatar=${firstVideo?.author?.avatar}")
                                // 保存到关注视频列表
                                followingVideos.clear()
                                followingVideos.addAll(videoList)
                                switchToFeedType(FeedType.FOLLOWING)
                                android.util.Log.d(TAG, "获取关注用户视频成功: ${videoList.size}条")
                            } else {
                                // 关注用户没有视频
                                followingVideos.clear()
                                showToast("暂无关注用户的视频")
                                // 切换到关注页面显示空列表
                                switchToFeedType(FeedType.FOLLOWING)
                            }
                        }
                        201 -> {
                            // 没有关注任何人
                            followingVideos.clear()
                            showToast("暂无关注，快去发现感兴趣的内容吧")
                            switchToFeedType(FeedType.FOLLOWING)
                        }
                        202 -> {
                            // 关注用户没有视频
                            followingVideos.clear()
                            showToast("暂无关注用户的视频")
                            switchToFeedType(FeedType.FOLLOWING)
                        }
                        else -> {
                            // 其他错误码，也允许进入关注页面，显示空状态
                            android.util.Log.w(TAG, "获取关注用户视频失败: ${body?.message}")
                            followingVideos.clear()
                            switchToFeedType(FeedType.FOLLOWING)
                        }
                    }
                } else {
                    // 请求失败，也允许进入关注页面，显示空状态
                    android.util.Log.w(TAG, "获取关注用户视频请求失败: ${response.code()}")
                    followingVideos.clear()
                    switchToFeedType(FeedType.FOLLOWING)
                }
                isLoadingFollowingVideos = false
            } catch (e: Exception) {
                android.util.Log.e(TAG, "获取关注用户视频异常", e)
                showToast("获取关注用户视频失败")
                isLoadingFollowingVideos = false
            }
        }
    }

    /**
     * 加载更多关注用户的视频（分页）
     */
    private fun loadMoreFollowingVideos() {
        if (isLoadingFollowingVideos || !hasFollowingMore) return
        if (currentFeedType != FeedType.FOLLOWING) return

        val currentUserId = getCurrentUserId() ?: 0L
        if (currentUserId <= 0) return

        isLoadingFollowingVideos = true
        followingCurrentPage++

        lifecycleScope.launch {
            try {
                val response = recommendApiService.getFollowingVideos(
                    userId = currentUserId,
                    page = followingCurrentPage,
                    pageSize = 10
                )

                if (response.isSuccessful) {
                    val body = response.body()
                    if (body?.code == 200 && body.data != null && body.data.videos.isNotEmpty()) {
                        val newVideos = body.data.videos
                        // 添加到关注视频列表
                        followingVideos.addAll(newVideos)
                        tiktokAdapter.addVideos(newVideos)
                        hasFollowingMore = body.data.hasMore
                        // 预加载前3条新视频
                        startVideoPreload(newVideos.take(3).toMutableList())
                        android.util.Log.d(TAG, "加载更多关注用户视频成功: ${newVideos.size}条, hasMore=$hasFollowingMore")
                    } else {
                        hasFollowingMore = false
                        showToast("暂无可播放的视频")
                    }
                } else {
                    hasFollowingMore = false
                    followingCurrentPage-- // 回滚页码
                }
                isLoadingFollowingVideos = false
            } catch (e: Exception) {
                android.util.Log.e(TAG, "加载更多关注用户视频异常", e)
                followingCurrentPage-- // 回滚页码
                isLoadingFollowingVideos = false
            }
        }
    }

    /**
     * 获取热门视频（点击"热点"Tab时调用）
     */
    private fun fetchHotVideos() {
        // 如果当前已经在热点Tab，且有热点视频，直接切换
        if (currentFeedType == FeedType.HOT && hotVideos.isNotEmpty()) {
            switchToFeedType(FeedType.HOT)
            return
        }

        // 重置分页状态
        hotCurrentPage = 1
        hasFeedMore = true
        isLoadingHotVideos = true

        lifecycleScope.launch {
            try {
                val response = recommendApiService.getHotVideos(
                    page = hotCurrentPage,
                    pageSize = 10
                )

                if (response.isSuccessful) {
                    val body = response.body()
                    if (body?.code == 200 && body.data != null && body.data.videos.isNotEmpty()) {
                        val videoList = body.data.videos.toMutableList()
                        hasFeedMore = body.data.hasMore
                        // 保存到热点视频列表
                        hotVideos.clear()
                        hotVideos.addAll(videoList)
                        switchToFeedType(FeedType.HOT)
                        android.util.Log.d(TAG, "获取热点视频成功: ${videoList.size}条")
                    } else {
                        // 没有热门视频
                        hotVideos.clear()
                        showToast("暂无热点视频")
                        switchToFeedType(FeedType.HOT)
                    }
                } else {
                    android.util.Log.w(TAG, "获取热点视频请求失败: ${response.code()}")
                    showToast("获取热点视频失败")
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "获取热点视频异常", e)
                showToast("获取热点视频失败")
            }
        }
    }
    
    /**
     * 从 SharedPreferences 加载历史观看视频列表
     */
    private fun loadVideoHistory(): List<Video> {
        return try {
            val prefs = getSharedPreferences(FEED_PREFS, Context.MODE_PRIVATE)
            val json = prefs.getString(FEED_VIDEOS_KEY, null) ?: return emptyList()
            val type = object : TypeToken<List<Video>>() {}.type
            feedGson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            android.util.Log.w(TAG, "加载视频历史记录失败", e)
            emptyList()
        }
    }

    /**
     * 将视频列表持久化到 SharedPreferences
     * 按 videoId 去重并限制最大条数为 MAX_HISTORY
     */
    private fun saveVideoHistory(videos: List<Video>) {
        try {
            val deduplicated = videos
                .distinctBy { it.videoId }
                .take(MAX_HISTORY)

            // 同步到 VideoCacheManager 永久 ID 注册表
            deduplicated.forEach { video ->
                videoCacheManager.registerVideoId(video.videoId.toString())
            }

            val json = feedGson.toJson(deduplicated)
            getSharedPreferences(FEED_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(FEED_VIDEOS_KEY, json)
                .apply()
        } catch (e: Exception) {
            android.util.Log.w(TAG, "保存视频历史记录失败", e)
        }
    }

    /**
     * 加载更多推荐视频（无限滚动）
     * 已登录用户：加载个性化推荐视频分页
     * 未登录用户：加载热门视频分页
     */
    private fun loadMoreFeedVideos() {
        if (isFeedLoadingMore || !hasFeedMore) return

        // 检查用户登录状态
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val token = prefs.getString("user_token", null)
        val userId = if (token != null) {
            try { JwtUtils.getUserIdFromToken(token) } catch (e: Exception) { 0L }
        } else 0L

        // 未登录用户：加载更多热门视频
        if (userId <= 0) {
            currentFeedType = FeedType.HOT
            loadMoreHotVideos()
            return
        }

        // 登录用户：加载推荐视频分页
        currentFeedType = FeedType.RECOMMEND
        isFeedLoadingMore = true
        feedCurrentPage++

        lifecycleScope.launch {
            try {
                val response = recommendApiService.getRecommendVideos(
                    userId = userId,
                    page = feedCurrentPage,
                    pageSize = 10,
                    refresh = false
                )

                if (response.isSuccessful) {
                    val body = response.body()
                    if (body?.code == 200 && body.data != null && body.data.videos.isNotEmpty()) {
                        val newVideos = body.data.videos
                        // 添加到推荐视频列表
                        recommendVideos.addAll(newVideos)
                        tiktokAdapter.addVideos(newVideos)
                        hasFeedMore = body.data.hasMore
                        // 预加载前3条新视频
                        startVideoPreload(newVideos.take(3).toMutableList())
                        // 持久化更新后的完整列表
                        saveVideoHistory(tiktokAdapter.getVideos())
                        android.util.Log.d(TAG, "加载更多视频成功: ${newVideos.size}条, hasMore=$hasFeedMore")
                    } else {
                        hasFeedMore = false
                    }
                } else {
                    hasFeedMore = false
                    android.util.Log.w(TAG, "加载更多视频失败: ${response.code()}")
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "加载更多视频异常", e)
                feedCurrentPage-- // 回滚页码以允许重试
            } finally {
                isFeedLoadingMore = false
            }
        }
    }

    /**
     * 使用视频列表设置适配器
     * 新推荐视频排在最前，历史观看视频追加在后（去重），用户可向上滑动查看历史
     */
    private fun setupAdapterWithVideos(videoList: MutableList<Video>) {
        // 加载历史记录并合并（新视频优先，历史视频追加，去除与新视频重复的条目）
        val history = loadVideoHistory()
        val newIds = videoList.map { it.videoId }.toSet()
        val uniqueHistory = history.filter { it.videoId !in newIds }
        val allVideos = (videoList + uniqueHistory).toMutableList()

        // 创建TikTok适配器
        tiktokAdapter = TiktokAdapter(this, allVideos,
            onCommentClickCallback = { video ->
                // 处理评论点击，显示底部弹窗
                showCommentBottomSheet(video)
            },
            onAvatarClickCallback = { video ->
                // 点击头像跳转到用户主页，先暂停当前播放的视频
                // 多次调用确保暂停成功
                pauseAllVideos()
                tiktokAdapter.pauseAllVideos(viewPagerRecyclerView)
                // 标记正在启动其他 Activity，避免 onStop 中清理播放器
                isStartingOtherActivity = true

                // 使用 Handler 延迟启动 Activity，确保视频已经暂停
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    val author = video.author
                    if (author != null) {
                        val intent = Intent(this@MainActivity, UserProfileActivity::class.java).apply {
                            putExtra("userId", author.userId)
                            putExtra("username", author.username ?: "")
                            putExtra("nickname", author.nickname ?: "")
                            putExtra("avatar", author.avatar ?: "")
                        }
                        startActivity(intent)
                    }
                }, 100)
            },
            onShareClickCallback = { video ->
                // 处理分享点击，显示分享类型选择底部弹窗
                showShareBottomSheet(video)
            },
            onLoginRequiredCallback = {
                // 未登录用户点击需要登录的操作时，跳转到登录页面
                UnifiedToast.showCenter(this, "请先登录后再进行操作", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                val intent = Intent(this, LoginActivity::class.java)
                startActivity(intent)
            },
            onReportClickCallback = { video ->
                // 处理举报点击
                Log.d("ReportClick", "举报按钮被点击, videoId=${video.videoId}")
                showReportDialog(video)
            }
        )
        videoViewPager.adapter = tiktokAdapter
        
        // 设置ViewPager2
        setupViewPager()
        
        // 持久化合并后的完整列表
        saveVideoHistory(allVideos)

        // 优化：减少延迟时间，提高首屏加载速度
        videoViewPager.post {
            videoViewPager.postDelayed({
                if (allVideos.isNotEmpty()) {
                    startPlay(0)
                    // 启动视频预加载
                    startVideoPreload(allVideos)
                    // 启动定时更新视频数据
                    startVideoStatsUpdate()
                }
            }, 100)
        }
    }
    
    /**
     * 设置视频触摸监听器（用于2倍速播放控制）
     * 注意：我们不在ViewPager2上设置监听器，因为它会干扰滑动
     */
    private fun setupVideoTouchListener() {
        // 不在ViewPager2上设置监听器，避免干扰滑动
        // 改为在Adapter的ViewHolder中处理
        Log.d(TAG, "Video touch listener setup deferred to adapter")
    }


    /**
     * 处理单次点击（播放/暂停）
     */
    private fun handleSingleTap() {
        Log.d(TAG, "Handling single tap - toggle play/pause")

        // 确保重置速度状态，避免残留的提示
        if (speedState != SpeedState.NORMAL) {
            cancelDoubleSpeed()
        }

        val videoView = getCurrentVideoView()
        if (videoView?.isPlaying() == true) {
            videoView.pause()
            videoView.showPauseIcon()
        } else {
            videoView?.play()
        }
    }

    /**
     * 处理双击（点赞或重新播放动画）
     */
    private fun handleDoubleTap() {
        Log.d(TAG, "Handling touch area double tap")
        handleVideoAreaDoubleTap()
    }

    // 视频区域双击检测相关变量
    private var videoTapCount = 0
    private var videoLastTapTime = 0L
    private var videoPendingSingleTap = false

    /**
     * 记录视频区域触摸按下
     */
    fun recordVideoTouchDown(event: MotionEvent) {
        lastTapX = event.x
        lastTapY = event.y
    }

    /**
     * 处理视频区域触摸抬起（双击检测）
     * @return true如果检测到双击，false如果是单击
     */
    fun handleVideoTouchUp(): Boolean {
        val currentTime = System.currentTimeMillis()
        videoTapCount++

        Log.d(TAG, "handleVideoTouchUp: tapCount=$videoTapCount, currentTime=$currentTime")

        if (videoTapCount == 1) {
            // 第一次点击，等待可能的第二次点击
            videoLastTapTime = currentTime
            videoPendingSingleTap = true

            // 启动双击超时定时器
            videoViewPager.postDelayed({
                if (videoPendingSingleTap && videoTapCount == 1) {
                    // 超时，执行单次点击（暂停/播放视频）
                    Log.d(TAG, "Video single tap timeout, toggling play/pause")
            getCurrentViewHolder()?.let { holder ->
                val position = holder.currentPosition
                if (position >= 0 && position < tiktokAdapter.getVideos().size) {
                    val video = tiktokAdapter.getVideos()[position]
                    // 直接调用ExoVideoView的播放/暂停方法
                    if (::tiktokAdapter.isInitialized) {
                        Log.d(TAG, "Calling toggleVideoPlayback")
                        tiktokAdapter.toggleVideoPlayback(holder)
                    }
                }
            }
            resetVideoTapState()
                }
            }, DOUBLE_TAP_TIMEOUT)

            return false // 第一次点击，不是双击

        } else if (videoTapCount == 2) {
            // 第二次点击，执行双击
            Log.d(TAG, "Double tap detected, executing double tap logic")
            handleVideoAreaDoubleTap()
            resetVideoTapState()
            Log.d(TAG, "Double tap processed, returning true")
            return true // 是双击
        }

        Log.d(TAG, "Unexpected tap count: $videoTapCount, returning false")
        return false
    }

    /**
     * 重置视频区域点击状态
     */
    private fun resetVideoTapState() {
        videoTapCount = 0
        videoPendingSingleTap = false
        videoLastTapTime = 0L
    }

    /**
     * 处理视频区域双击
     */
    private fun handleVideoAreaDoubleTap() {
        Log.d(TAG, "Handling video area double tap")
        // 获取当前视频
        getCurrentViewHolder()?.let { holder ->
            val position = holder.currentPosition
            if (position >= 0 && position < tiktokAdapter.getVideos().size) {
                val video = tiktokAdapter.getVideos()[position]

                // 触发手机震动
                vibrateDevice()

                // 检查是否已点赞
                if (video.isLiked) {
                    // 已点赞，重新播放点赞动画
                    Log.d(TAG, "Video already liked, replaying like animation")
                    if (::tiktokAdapter.isInitialized) {
                        tiktokAdapter.replayLikeAnimation(holder)
                    }
                } else {
                    // 未点赞，执行点赞逻辑
                    Log.d(TAG, "Video not liked, performing like action")
                    if (::tiktokAdapter.isInitialized) {
                        tiktokAdapter.performLikeClick(video)
                    }
                }
            }
        }
    }

    /**
     * 触发手机震动
     */
    private fun vibrateDevice() {
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            vibrator?.let {
                if (it.hasVibrator()) {  // 检查设备是否支持震动
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        it.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        it.vibrate(50)
                    }
                } else {
                    Log.d(TAG, "Device does not support vibration")
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Vibrate permission not granted, skipping vibration")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to vibrate device", e)
        }
    }

    /**
     * 将触摸坐标转换为视频View的坐标系
     */
    private fun convertTapCoordinatesToVideoView(holder: RecyclerView.ViewHolder, tapX: Float, tapY: Float): Pair<Float, Float> {
        // 获取触摸区域的View
        val touchArea = if (isInLeftSide) leftTouchArea else if (isInRightSide) rightTouchArea else null

        if (touchArea != null) {
            // 计算触摸区域相对于屏幕的偏移
            val touchAreaLocation = IntArray(2)
            touchArea.getLocationOnScreen(touchAreaLocation)
            val touchAreaX = touchAreaLocation[0]
            val touchAreaY = touchAreaLocation[1]

            // 计算视频View相对于屏幕的偏移
            val videoViewLocation = IntArray(2)
            holder.itemView.getLocationOnScreen(videoViewLocation)
            val videoViewX = videoViewLocation[0]
            val videoViewY = videoViewLocation[1]

            // 转换坐标：触摸点在视频View中的相对位置
            val relativeX = touchAreaX + tapX - videoViewX
            val relativeY = touchAreaY + tapY - videoViewY

            Log.d(TAG, "Converting coordinates: touchArea($touchAreaX,$touchAreaY) + tap($tapX,$tapY) - videoView($videoViewX,$videoViewY) = ($relativeX,$relativeY)")
            return Pair(relativeX, relativeY)
        } else {
            // 如果是视频区域的触摸，直接使用原始坐标（已经是视频View坐标系）
            Log.d(TAG, "Using video area coordinates directly: ($tapX,$tapY)")
            return Pair(tapX, tapY)
        }
    }

    /**
     * 处理长按（开始2倍速）
     */
    private fun handleLongPress() {
        Log.d(TAG, "Handling long press - enter speed mode")
        // 直接进入长按状态，不需要再检测
        isLongPressing = true
        touchStartY = 0f // 重置滑动检测

        // 根据当前位置获取触摸的Y坐标（用于滑动检测）
        val currentView = getCurrentVideoView()
        if (currentView != null) {
            // 获取触摸位置的Y坐标
            val location = IntArray(2)
            currentView.getLocationOnScreen(location)
            touchStartY = location[1].toFloat() + currentView.height / 2f // 屏幕中央
        } else {
            touchStartY = resources.displayMetrics.heightPixels / 2f // 默认屏幕中央
        }

        onLongPressDetected()
    }

    /**
     * 处理长按后的滑动
     */
    private fun handleLongPressScroll(event: android.view.MotionEvent) {
        if (!isLongPressing) return

        val currentY = event.y
        val deltaY = currentY - touchStartY
        lastDeltaY = deltaY // 更新最后的滑动距离

        Log.d(TAG, "Long press scroll: currentY=${currentY}, touchStartY=${touchStartY}, deltaY=${deltaY}, currentState=${speedState}")

        // 根据当前状态和滑动方向更新提示文本
        when (speedState) {
            SpeedState.SPEED_PENDING -> {
                if (deltaY > 30) { // 当前位置在起始位置下方超过阈值（降低阈值）
                    updateSpeedHint("松开锁定2倍速")
                } else { // 当前位置在阈值内（可以上滑撤销）
                    updateSpeedHint("下滑锁定2倍速")
                }
            }
            SpeedState.SPEED_LOCKED -> {
                if (deltaY > 30) { // 当前位置在起始位置下方超过阈值（想取消）（降低阈值）
                    updateSpeedHint("松手取消2倍速")
                } else { // 当前位置在阈值内（不想取消）
                    updateSpeedHint("保持2倍速")
                }
            }
            else -> {}
        }
    }

    /**
     * 处理长按后的抬起事件
     */
    private fun handleLongPressUp(wasLongPress: Boolean = isLongPressing, finalDeltaY: Float = lastDeltaY) {
        Log.d(TAG, "handleLongPressUp() called - START, wasLongPress: $wasLongPress, finalDeltaY: $finalDeltaY")
        // 使用传入的finalDeltaY，避免被重置的问题
        val deltaY = finalDeltaY
        Log.d(TAG, "Using deltaY: $deltaY")
        // 注意：长按状态重置已经在ACTION_UP中处理过了

        if (wasLongPress) {
            Log.d(TAG, "Long press up: deltaY=${deltaY}, speedState=${speedState}, touchStartY=${touchStartY}")

            Log.d(TAG, "Processing speedState: $speedState")
            when (speedState) {
                SpeedState.SPEED_PENDING -> {
                    if (deltaY > 30) { // 滑动距离超过阈值，锁定2倍速
                        Log.d(TAG, "Locking double speed due to slide down (deltaY: ${deltaY})")
                        lockDoubleSpeed()
                    } else {
                        // 滑动距离不够，默认取消
                        Log.d(TAG, "Simple long press, canceling double speed from PENDING state")
                        Log.d(TAG, "About to call cancelDoubleSpeed()")
                        cancelDoubleSpeed()
                        Log.d(TAG, "cancelDoubleSpeed() called")
                    }
                }
                SpeedState.SPEED_LOCKED -> {
                    Log.d(TAG, "Processing SPEED_LOCKED state")
                    if (deltaY > 30) { // 最终位置在起始位置下方超过30像素（用户想取消）（降低阈值）
                        Log.d(TAG, "Canceling double speed from locked state (final delta: ${deltaY})")
                        cancelDoubleSpeed()
                    } else {
                        Log.d(TAG, "Keeping double speed locked (final delta: ${deltaY})")
                        // 不做任何改变，隐藏提示
                        hideSpeedHintOverlay()
                    }
                }
                else -> {
                    Log.d(TAG, "Processing else state: $speedState")
                    // 确保在任何其他状态下都隐藏覆盖层
                    hideSpeedHintOverlay()
                }
            }
        } else {
            Log.d(TAG, "Not a long press, skipping")
        }

        // 确保长按状态被重置，但不重置lastDeltaY（已经在上面使用了）
        isLongPressing = false

        Log.d(TAG, "handleLongPressUp() called - END")
    }

    /**
     * 处理视频触摸事件（保留兼容性）
     */
    private fun handleVideoTouchEvent(event: android.view.MotionEvent) {
        Log.d(TAG, "Touch event: action=${event.action}, x=${event.x}, y=${event.y}")
        when (event.action) {
            android.view.MotionEvent.ACTION_DOWN -> {
                handleTouchDown(event)
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                handleTouchMove(event)
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                handleTouchUp(event)
            }
        }
    }

    /**
     * 处理触摸按下事件
     */
    private fun handleTouchDown(event: android.view.MotionEvent) {
        touchStartX = event.x
        touchStartY = event.y
        longPressStartTime = System.currentTimeMillis()

        // 判断触摸位置是否在两侧区域
        val screenWidth = resources.displayMetrics.widthPixels.toFloat()
        val leftSideEnd = screenWidth * SIDE_AREA_WIDTH_RATIO
        val rightSideStart = screenWidth * (1 - SIDE_AREA_WIDTH_RATIO)

        isInLeftSide = touchStartX <= leftSideEnd
        isInRightSide = touchStartX >= rightSideStart

        Log.d(TAG, "Touch down: x=${touchStartX}, y=${touchStartY}, screenWidth=${screenWidth}")
        Log.d(TAG, "Left end: ${leftSideEnd}, right start: ${rightSideStart}")
        Log.d(TAG, "In left side: $isInLeftSide, in right side: $isInRightSide")

        // 如果在两侧区域，延迟1.5秒后触发长按
        if (isInLeftSide || isInRightSide) {
            Log.d(TAG, "Starting long press timer (1.5s delay)")
            longPressPending = true
            longPressHandler.postDelayed(longPressRunnable, LONG_PRESS_DELAY)
        } else {
            Log.d(TAG, "Not in side areas, skipping long press")
        }
    }

    /**
     * 处理触摸移动事件
     */
    private fun handleTouchMove(event: android.view.MotionEvent) {
        if (!isLongPressing) return

        val currentY = event.y
        val deltaY = currentY - touchStartY

        Log.d(TAG, "Touch move: deltaY=${deltaY}, currentState=${speedState}")

        // 根据当前状态和滑动方向更新提示文本
        when (speedState) {
            SpeedState.SPEED_PENDING -> {
                if (deltaY > 30) { // 向下滑动（降低阈值）
                    updateSpeedHint("松开锁定2倍速")
                } else if (deltaY < -30) { // 向上滑动（降低阈值）
                    updateSpeedHint("下滑锁定2倍速")
                } else {
                    updateSpeedHint("下滑锁定2倍速")
                }
            }
            SpeedState.SPEED_LOCKED -> {
                if (deltaY > 30) { // 向下滑动（降低阈值）
                    updateSpeedHint("松手取消2倍速")
                } else if (deltaY < -30) { // 向上滑动（降低阈值）
                    updateSpeedHint("下滑松手取消2倍速")
                } else {
                    updateSpeedHint("下滑松手取消2倍速")
                }
            }
            else -> {}
        }
    }

    /**
     * 处理触摸抬起事件
     */
    private fun handleTouchUp(event: android.view.MotionEvent) {
        // 取消可能的长按延迟触发
        longPressPending = false
        longPressHandler.removeCallbacks(longPressRunnable)

        val wasLongPress = isLongPressing
        // 重置长按状态
        isLongPressing = false

        Log.d(TAG, "Touch up: wasLongPress=${wasLongPress}, currentState=${speedState}")

        if (wasLongPress) {
            val currentY = event.y
            val deltaY = currentY - touchStartY

            Log.d(TAG, "Touch up: deltaY=${deltaY}")

            when (speedState) {
                SpeedState.SPEED_PENDING -> {
                    if (deltaY > 30) { // 向下滑动超过阈值（降低阈值）
                        // 锁定2倍速
                        Log.d(TAG, "Locking double speed")
                        lockDoubleSpeed()
                    } else {
                        // 取消2倍速，返回正常播放
                        Log.d(TAG, "Canceling double speed")
                        cancelDoubleSpeed()
                    }
                }
                SpeedState.SPEED_LOCKED -> {
                    if (deltaY > 30) { // 向下滑动超过阈值（降低阈值）
                        // 取消2倍速
                        Log.d(TAG, "Canceling double speed from locked state")
                        cancelDoubleSpeed()
                    } else {
                        // 保持2倍速状态
                        Log.d(TAG, "Keeping double speed locked")
                        // 不做任何改变
                    }
                }
                else -> {}
            }
        } else {
            // 短按，不处理
            Log.d(TAG, "Short press, no action")
        }
    }


    /**
     * 长按检测到后的处理
     */
    private fun onLongPressDetected() {
        Log.d(TAG, "Long press detected! Current state: $speedState, isLongPressing: $isLongPressing")
        when (speedState) {
            SpeedState.NORMAL -> {
                // 进入2倍速待确认状态
                Log.d(TAG, "Entering speed pending state")
                enterSpeedPendingState()
            }
            SpeedState.SPEED_LOCKED -> {
                // 进入取消2倍速的提示状态
                Log.d(TAG, "Entering speed cancel state")
                enterSpeedCancelState()
            }
            else -> {
                Log.d(TAG, "Long press ignored, current state: $speedState")
            }
        }
    }

    /**
     * 进入2倍速待确认状态
     */
    private fun enterSpeedPendingState() {
        speedState = SpeedState.SPEED_PENDING

        // 设置2倍速播放（不暂停视频）
        getCurrentVideoView()?.setPlaybackSpeed(2.0f)

        // 隐藏视频图标
        hideVideoIcons()

        // 显示速度提示覆盖层（在底部导航栏上方）
        showSpeedHintOverlay("下滑锁定2倍速")

        // 不显示底部导航栏覆盖层，保持导航栏可见
    }

    /**
     * 进入取消2倍速状态
     */
    private fun enterSpeedCancelState() {
        // 状态保持为SPEED_LOCKED，但显示取消提示
        showSpeedHintOverlay("下滑松手取消2倍速")
        // 不显示底部导航栏覆盖层，保持导航栏可见
    }

    /**
     * 锁定2倍速播放
     */
    private fun lockDoubleSpeed() {
        speedState = SpeedState.SPEED_LOCKED
        // 确保播放速度为2倍速
        getCurrentVideoView()?.setPlaybackSpeed(2.0f)
        hideSpeedHintOverlay()
        // 修改首页按钮文本并开始动画
        updateHomeButtonForSpeedMode(true)
        // 保持2倍速和图标隐藏状态
    }

    /**
     * 取消2倍速播放
     */
    private fun cancelDoubleSpeed() {
        Log.d(TAG, "Canceling double speed - resetting to normal")
        speedState = SpeedState.NORMAL

        // 恢复正常速度
        val videoView = getCurrentVideoView()
        if (videoView != null) {
            Log.d(TAG, "Resetting playback speed to normal")
            videoView.resetPlaybackSpeed()

            // 强制设置播放器速度，确保立即生效
            videoView.setPlaybackSpeed(1.0f)

            Log.d(TAG, "Current playback speed after reset: ${videoView.getPlaybackSpeed()}")
        } else {
            Log.w(TAG, "No current video view found for speed reset")
        }

        // 显示视频图标
        showVideoIcons()

        // 隐藏所有提示
        hideSpeedHintOverlay()
        hideBottomNavOverlay()

        // 强制隐藏覆盖层，确保立即生效
        if (::speedHintContainer.isInitialized) {
            speedHintContainer.animate().cancel()
            speedHintContainer.visibility = View.GONE
        }
        if (::bottomNavOverlay.isInitialized) {
            bottomNavOverlay.animate().cancel()
            bottomNavOverlay.visibility = View.GONE
        }

        // 恢复首页按钮状态
        updateHomeButtonForSpeedMode(false)

        Log.d(TAG, "Double speed canceled successfully")
    }

    /**
     * 更新速度提示文本
     */
    private fun updateSpeedHint(text: String) {
        if (::speedHintOverlay.isInitialized) {
            speedHintOverlay.text = text
        }
    }

    /**
     * 更新首页按钮显示（2倍速模式）
     */
    private fun updateHomeButtonForSpeedMode(isSpeedMode: Boolean) {
        try {
            val menu = bottomNavigationView.menu
            val homeItem = menu.findItem(R.id.nav_home)

            if (isSpeedMode) {
                // 进入2倍速模式：修改文本为"倍速x2"并开始动画
                originalHomeTitle = homeItem.title.toString()
                homeItem.title = "倍速x2"
                startHomeButtonPulseAnimation()
            } else {
                // 退出2倍速模式：恢复原始文本并停止动画
                homeItem.title = originalHomeTitle
                stopHomeButtonPulseAnimation()
            }
        } catch (e: Exception) {
            Log.e(TAG, "更新首页按钮状态失败", e)
        }
    }

    /**
     * 开始首页按钮脉冲动画
     */
    private fun startHomeButtonPulseAnimation() {
        if (isHomeButtonAnimating) return

        try {
            // 获取首页菜单项的View
            val menuView = bottomNavigationView.getChildAt(0) as? com.google.android.material.bottomnavigation.BottomNavigationMenuView
            val homeItemView = menuView?.getChildAt(0) as? com.google.android.material.bottomnavigation.BottomNavigationItemView

            homeItemView?.let { itemView ->
                isHomeButtonAnimating = true

                // 创建缩放动画
                val scaleX = android.animation.ObjectAnimator.ofFloat(itemView, "scaleX", 1.0f, 1.2f, 1.0f)
                val scaleY = android.animation.ObjectAnimator.ofFloat(itemView, "scaleY", 1.0f, 1.2f, 1.0f)

                // 设置动画属性
                scaleX.duration = 800
                scaleY.duration = 800
                scaleX.repeatCount = android.animation.ObjectAnimator.INFINITE
                scaleY.repeatCount = android.animation.ObjectAnimator.INFINITE
                scaleX.repeatMode = android.animation.ObjectAnimator.REVERSE
                scaleY.repeatMode = android.animation.ObjectAnimator.REVERSE

                // 创建动画集合
                val animatorSet = android.animation.AnimatorSet()
                animatorSet.playTogether(scaleX, scaleY)
                animatorSet.start()

                // 保存动画引用以便后续停止
                itemView.tag = animatorSet
            }
        } catch (e: Exception) {
            Log.e(TAG, "开始首页按钮动画失败", e)
            isHomeButtonAnimating = false
        }
    }

    /**
     * 停止首页按钮脉冲动画
     */
    private fun stopHomeButtonPulseAnimation() {
        if (!isHomeButtonAnimating) return

        try {
            // 获取首页菜单项的View
            val menuView = bottomNavigationView.getChildAt(0) as? com.google.android.material.bottomnavigation.BottomNavigationMenuView
            val homeItemView = menuView?.getChildAt(0) as? com.google.android.material.bottomnavigation.BottomNavigationItemView

            homeItemView?.let { itemView ->
                // 停止动画
                val animatorSet = itemView.tag as? android.animation.AnimatorSet
                animatorSet?.cancel()

                // 重置缩放
                itemView.scaleX = 1.0f
                itemView.scaleY = 1.0f

                // 清除引用
                itemView.tag = null
            }

            isHomeButtonAnimating = false
        } catch (e: Exception) {
            Log.e(TAG, "停止首页按钮动画失败", e)
            isHomeButtonAnimating = false
        }
    }

    /**
     * 隐藏视频交互元素（用于拖动进度条时）
     */
    private fun hideVideoInteractionElements() {
        getCurrentViewHolder()?.let { holder ->
            try {
                // 隐藏用户信息区域（包含用户名、描述、音乐信息等）
                holder.userInfoContainer?.visibility = View.GONE

                // 隐藏右侧交互区域（头像、点赞、评论、收藏、转发等）
                holder.rightInteractionArea?.visibility = View.GONE

                // 隐藏唱片图标
                holder.musicDisc?.visibility = View.GONE
            } catch (e: Exception) {
                Log.e(TAG, "隐藏视频交互元素失败", e)
            }
        }
    }

    /**
     * 显示视频交互元素（用于停止拖动进度条时）
     */
    private fun showVideoInteractionElements() {
        // 延迟并在ViewPager线程上执行，确保ViewHolder可用（避免onStopTracking时holder为null）
        try {
            videoViewPager.postDelayed({
                val holder = getCurrentViewHolder()
                holder?.let {
                    try {
                        it.userInfoContainer.visibility = View.VISIBLE
                        it.rightInteractionArea.visibility = View.VISIBLE
                        it.musicDisc.visibility = View.VISIBLE
                    } catch (e: Exception) {
                        Log.e(TAG, "显示视频交互元素失败", e)
                    }
                }
            }, 60)
        } catch (e: Exception) {
            Log.e(TAG, "延迟显示视频交互元素失败", e)
        }
    }

    /**
     * 设置ViewPager2
     */
    private fun setupViewPager() {
        // 设置垂直滑动方向（模仿抖音）
        videoViewPager.orientation = ViewPager2.ORIENTATION_VERTICAL
        
        // 设置预加载页面数量 - 设置为1以减少内存使用和日志输出
        videoViewPager.offscreenPageLimit = 1
        
        // 禁用过度滚动
        videoViewPager.overScrollMode = View.OVER_SCROLL_NEVER
        
        // 获取ViewPager2内部的RecyclerView
        viewPagerRecyclerView = videoViewPager.getChildAt(0) as RecyclerView
        
        // 触摸监听器现在通过Adapter设置

        // 设置页面变化监听
        videoViewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            private var currentItem = 0
            private var isReverseScroll = false

            override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
                super.onPageScrolled(position, positionOffset, positionOffsetPixels)
                if (position != currentItem) {
                    isReverseScroll = position < currentItem
                }
            }

            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                if (position == currentPosition) return

                // 用户划走时，上报当前视频的观看情况
                reportCurrentVideoWatch()

                PerformanceMonitor.startTiming("page_switch")
                PerformanceMonitor.incrementCounter("page_switches")

                videoViewPager.post {
                    startPlay(position)
                    // 预加载更多视频
                    preloadMoreVideos(position)

                    // 当距离列表末尾只剩3个视频时，自动加载下一页
                    val total = tiktokAdapter.getVideos().size
                    if (position >= total - 3 && !isFeedLoadingMore) {
                        // 根据当前Feed类型加载不同的分页
                        when (currentFeedType) {
                            FeedType.RECOMMEND -> {
                                if (hasFeedMore) loadMoreFeedVideos()
                            }
                            FeedType.FOLLOWING -> {
                                if (hasFollowingMore) loadMoreFollowingVideos()
                            }
                            FeedType.HOT -> {
                                if (hasFeedMore && isLoadingHotVideos) loadMoreFeedVideos()
                            }
                        }
                    }

                    PerformanceMonitor.endTiming("page_switch")
                }
            }

            override fun onPageScrollStateChanged(state: Int) {
                super.onPageScrollStateChanged(state)
                if (state == ViewPager2.SCROLL_STATE_DRAGGING) {
                    currentItem = videoViewPager.currentItem
                }
                if (state == ViewPager2.SCROLL_STATE_IDLE) {
                    videoCachePreloadManager.resumePreload(currentPosition, isReverseScroll)
                } else {
                    videoCachePreloadManager.pausePreload(currentPosition, isReverseScroll)
                }
            }
        })
    }

    /**
     * 上报当前视频的观看情况（用户划走时调用）
     */
    private fun reportCurrentVideoWatch() {
        val userId = getCurrentUserId() ?: 0L
        if (userId <= 0) return

        val childCount = viewPagerRecyclerView.childCount
        for (i in 0 until childCount) {
            val itemView = viewPagerRecyclerView.getChildAt(i)
            val viewHolder = itemView.tag as? TiktokAdapter.TiktokViewHolder
            if (viewHolder?.position == currentPosition) {
                val video = tiktokAdapter.getVideos()[currentPosition]
                val videoView = viewHolder.videoView

                // 如果视频还未完成观看，获取当前观看时长并上报
                if (!viewHolder.isVideoCompleted) {
                    val currentPositionMs = videoView.getCurrentPosition()
                    val durationMs = videoView.getDuration()
                    if (durationMs > 0 && currentPositionMs > 0) {
                        val watchDurationSec = (currentPositionMs / 1000).toInt()
                        val watchProgress = currentPositionMs.toFloat() / durationMs.toFloat()
                        val isCompleted = if (watchProgress > 0.9f) 1 else 0

                        BehaviorReporter.reportWatch(
                            videoId = video.videoId,
                            watchDuration = watchDurationSec,
                            watchProgress = watchProgress,
                            isCompleted = isCompleted
                        )
                        Log.d(TAG, "用户划走视频，上报观看记录: videoId=${video.videoId}, duration=${watchDurationSec}s, isCompleted=$isCompleted")
                    }
                }
                break
            }
        }
    }
    
    /**
     * 开始播放视频 - 性能优化版本
     * @param position 视频在列表中的位置
     * @param startPositionMs 可选的起始播放位置（毫秒），如果为null则从保存的进度开始或不指定
     * @param allowRetryFromBeginning 是否允许在播放失败时自动从头重试一次
     */
    private fun startPlay(position: Int, startPositionMs: Long? = null, allowRetryFromBeginning: Boolean = true) {
        if (!::viewPagerRecyclerView.isInitialized) return
        // 先暂停所有视频，避免多个视频同时播放
        pauseAllVideos(saveProgress = false)

        // 获取当前用户ID
        val currentUserId = getCurrentUserId() ?: 0L

        val childCount = viewPagerRecyclerView.childCount
        for (i in 0 until childCount) {
            val itemView = viewPagerRecyclerView.getChildAt(i)
            val viewHolder = itemView.tag as? TiktokAdapter.TiktokViewHolder
            if (viewHolder?.position == position) {
                val video = tiktokAdapter.getVideos()[position]

                // 优化：确保视频数据已设置，然后开始播放
                viewHolder.videoView.setVideoData(video)

                // 检查是否是新的视频（第一次播放）或同一视频重新播放
                val isNewVideo = viewHolder.lastPlayedVideoId != video.videoId
                val wasCompleted = viewHolder.isVideoCompleted

                // 如果是新的视频或之前的视频已经完成过一次，需要重新上报开始
                if (isNewVideo || wasCompleted) {
                    // 上报观看开始行为
                    if (currentUserId > 0) {
                        BehaviorReporter.reportWatch(
                            videoId = video.videoId,
                            watchDuration = 0,
                            watchProgress = 0f,
                            isCompleted = 0  // 0-未看完
                        )
                    }
                    // 重置完成状态
                    viewHolder.isVideoCompleted = false
                }
                // 记录当前播放的视频ID
                viewHolder.lastPlayedVideoId = video.videoId

                // 记录上次上报的时间和进度
                var lastReportTime = System.currentTimeMillis()
                val reportInterval = 3000L // 最少3秒上报一次

                // 设置进度更新监听器
                viewHolder.videoView.setProgressUpdateListener(object : com.tiktok.android_app.widget.ExoVideoView.ProgressUpdateListener {
                    override fun onProgressUpdate(currentPosition: Long, duration: Long, progress: Int) {
                        updateProgressBar(currentPosition, duration, progress, showTime = false)
                        // 如果视频已完成，不再上报任何进度
                        if (viewHolder.isVideoCompleted) return

                        // 上报观看进度（每3秒上报一次）
                        if (currentUserId > 0 && duration > 0) {
                            val watchProgress = currentPosition.toFloat() / duration.toFloat()
                            val currentTime = System.currentTimeMillis()
                            val timeDiff = currentTime - lastReportTime

                            if (timeDiff >= reportInterval) {
                                val watchDurationSec = (currentPosition / 1000).toInt()
                                val isCompleted = if (watchProgress > 0.9f) 1 else 0
                                BehaviorReporter.reportWatch(
                                    videoId = video.videoId,
                                    watchDuration = watchDurationSec,
                                    watchProgress = watchProgress,
                                    isCompleted = isCompleted
                                )
                                lastReportTime = currentTime
                            }
                        }
                    }

                    override fun onSeekRequested(position: Long) {
                        // 可以在这里添加额外的seek处理逻辑
                    }
                })

                // 设置视频播放完成监听器
                viewHolder.videoView.setVideoCompletionListener(object : com.tiktok.android_app.widget.ExoVideoView.VideoCompletionListener {
                    override fun onVideoCompleted(videoId: Long, watchDuration: Int, isLoopReplayed: Boolean) {
                        // 第一次播放完成（非循环重播）时上报完成
                        if (!isLoopReplayed && !viewHolder.isVideoCompleted) {
                            viewHolder.isVideoCompleted = true
                            if (currentUserId > 0) {
                                BehaviorReporter.reportWatch(
                                    videoId = videoId,
                                    watchDuration = watchDuration,
                                    watchProgress = 1.0f,
                                    isCompleted = 1  // 1-已看完
                                )
                                Log.d(TAG, "视频播放完成上报: videoId=$videoId, duration=${watchDuration}s")
                            }
                        }
                        // 循环重播时不上报
                    }
                })

                // 恢复播放进度：如果指定了起始位置，则使用；否则尝试获取保存的进度
                val restorePosition = startPositionMs ?: run {
                    val savedProgress = videoProgressManager.getVideoProgress(video.videoId.toString())
                    if (savedProgress != null && videoProgressManager.shouldRestoreProgress(savedProgress)) {
                        Log.d(TAG, "恢复播放进度: videoId=${video.videoId}, position=${savedProgress.position}ms")
                        savedProgress.position
                    } else {
                        null
                    }
                }

                // 延迟一小段时间确保视频准备就绪
                viewHolder.videoView.post {
                    viewHolder.videoView.start()
                    // 如果需要恢复播放进度，在视频准备好后seek到指定位置
                    if (restorePosition != null && restorePosition > 0) {
                        viewHolder.videoView.postDelayed({
                            viewHolder.videoView.seekTo(restorePosition)
                            Log.d(TAG, "已seek到保存的播放位置: ${restorePosition}ms")
                        }, 100)
                    }

                    // 安全兜底：如果这次是从非首页恢复播放，且播放器内部出现异常导致无法真正开始播放，
                    // 则在短暂延迟后检测一次播放状态，如果仍未开始播放，则清除进度并从头重试一次。
                    if (allowRetryFromBeginning) {
                        viewHolder.videoView.postDelayed({
                            try {
                                // 仍然在首页、仍然是同一个位置的视频，且当前Tab为首页时才进行兜底
                                if (currentTab == MainTab.HOME &&
                                    isOnHomePage &&
                                    this.currentPosition == position) {

                                    val isPlayingNow = viewHolder.videoView.isPlaying()
                                    val duration = viewHolder.videoView.getDuration()

                                    // duration<=0 或者还没开始真正播放，都认为本次恢复失败
                                    if (!isPlayingNow || duration <= 0L) {
                                        Log.w(
                                            TAG,
                                            "检测到视频无法正常恢复播放，清除进度并从头重试: " +
                                                    "videoId=${video.videoId}, duration=$duration, isPlaying=$isPlayingNow"
                                        )
                                        try {
                                            videoProgressManager.clearVideoProgress(video.videoId.toString())
                                        } catch (e: Exception) {
                                            Log.w(TAG, "清除视频进度失败: ${e.message}")
                                        }
                                        // 从头开始播放（起始位置=0），且不再进行二次兜底，避免无限重试
                                        startPlay(position, startPositionMs = 0L, allowRetryFromBeginning = false)
                                    }
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "播放兜底检测时发生异常: ${e.message}")
                            }
                        }, 1500L)
                    }
                }

                currentPosition = position
                break
            }
        }
    }
    
    /**
     * 打开视频播放页面
     * 用于"我"页面点击视频后的全屏播放
     * 支持在当前Tab内的多条视频之间滑动
     * @param isOwnProfile 是否为自己的主页（true则显示更多按钮，false则隐藏更多按钮但启用点赞评论收藏功能）
     */
    private fun openVideoPlayActivity(videos: List<VideoItem>, position: Int, isOwnProfile: Boolean = false) {
        try {
            // 显式暂停首页所有视频，确保不会继续播放
            pauseAllVideos(saveProgress = false)

            val intent = VideoPlayActivity.newIntent(this, videos, position, isOwnProfile)
            startActivityForResult(intent, REQUEST_CODE_VIDEO_PLAY)
            // 添加过渡动画
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        } catch (e: Exception) {
            Log.e(TAG, "打开视频播放页面失败: ${e.message}")
        }
    }
    
    /**
     * 暂停所有视频并保存播放进度
     */
    private fun pauseAllVideos(saveProgress: Boolean = true) {
        if (!::viewPagerRecyclerView.isInitialized || !::tiktokAdapter.isInitialized) return

        // 方法1：通过 viewPagerRecyclerView 的直接子视图暂停
        val childCount = viewPagerRecyclerView.childCount
        for (i in 0 until childCount) {
            val itemView = viewPagerRecyclerView.getChildAt(i)
            pauseViewHolder(itemView, saveProgress)
        }

        // 方法2：通过 RecyclerView 的回收池获取所有可见的 ViewHolder
        try {
            val recyclerView = viewPagerRecyclerView.getChildAt(0) as? RecyclerView
            recyclerView?.let { rv ->
                for (i in 0 until rv.childCount) {
                    val itemView = rv.getChildAt(i)
                    pauseViewHolder(itemView, saveProgress)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "通过RecyclerView暂停视频失败: ${e.message}")
        }

        // 方法3：直接调用 TiktokAdapter 中管理的播放器进行暂停
        // 确保所有播放器都被暂停
        try {
            tiktokAdapter.pauseAllVideos(viewPagerRecyclerView)
        } catch (e: Exception) {
            Log.w(TAG, "通过TiktokAdapter暂停视频失败: ${e.message}")
        }
    }

    /**
     * 暂停单个 ViewHolder 中的视频
     */
    private fun pauseViewHolder(itemView: View?, saveProgress: Boolean) {
        if (itemView == null) return
        val viewHolder = itemView.tag as? TiktokAdapter.TiktokViewHolder
        if (viewHolder != null) {
            // 保存当前播放进度
            if (saveProgress) {
                val video = tiktokAdapter.getVideos().getOrNull(viewHolder.currentPosition)
                if (video != null) {
                    try {
                        val currentPosition = viewHolder.videoView.getCurrentPosition()
                        val duration = viewHolder.videoView.getDuration()
                        if (currentPosition > 0 && duration > 0) {
                            val progress = ((currentPosition * 100) / duration).toInt()
                            videoProgressManager.saveVideoProgress(video, currentPosition, duration, progress)
                            Log.d(TAG, "保存播放进度: videoId=${video.videoId}, position=${currentPosition}ms, progress=${progress}%")
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "保存播放进度失败: ${e.message}")
                    }
                }
            }
            try {
                viewHolder.videoView.pause()
            } catch (e: Exception) {
                Log.w(TAG, "暂停视频失败: ${e.message}")
            }
        }
    }

    /**
     * 启动定时更新视频数据
     */
    private fun startVideoStatsUpdate() {
        statsUpdateRunnable = object : Runnable {
            override fun run() {
                updateCurrentVideoStats()
                statsUpdateHandler.postDelayed(this, STATS_UPDATE_INTERVAL)
            }
        }
        statsUpdateHandler.post(statsUpdateRunnable!!)
    }

    /**
     * 停止定时更新视频数据
     */
    private fun stopVideoStatsUpdate() {
        statsUpdateRunnable?.let {
            statsUpdateHandler.removeCallbacks(it)
        }
        statsUpdateRunnable = null
    }

    /**
     * 更新当前视频的统计数据（点赞、评论、收藏、分享数）
     */
    private fun updateCurrentVideoStats() {
        val videos = tiktokAdapter.getVideos()
        if (videos.isEmpty() || currentPosition >= videos.size) return

        val currentVideo = videos[currentPosition]
        val videoId = currentVideo.videoId

        // 获取当前用户ID
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val token = prefs.getString("user_token", null)
        val userId = if (token != null) {
            try {
                JwtUtils.getUserIdFromToken(token)
            } catch (e: Exception) {
                0L
            }
        } else {
            0L
        }

        lifecycleScope.launch {
            try {
                val response = videoApiService.getVideoDetail(videoId, userId)
                if (response.isSuccessful) {
                    val videoDetail = response.body()?.data
                    if (videoDetail != null) {
                        // 检查视频状态是否为5（下架）- status为null时默认为2（已完成）
                        val videoStatus = videoDetail.status ?: 2
                        if (videoStatus == 5) {
                            Log.d(TAG, "Video removed detected: videoId=$videoId, status=5")
                            withContext(Dispatchers.Main) {
                                handleRemovedVideo()
                            }
                            return@launch
                        }

                        // 更新适配器中的视频数据
                        val updatedVideo = currentVideo.copy(
                            likeCount = videoDetail.likeCount,
                            commentCount = videoDetail.commentCount,
                            shareCount = videoDetail.shareCount,
                            favoriteCount = videoDetail.favoriteCount,
                            isLiked = videoDetail.isLiked,
                            isFavorited = videoDetail.isCollected
                        )
                        tiktokAdapter.updateVideoStats(currentPosition, updatedVideo)
                    }
                } else if (response.code() == 404) {
                    // 视频已被删除或不存在（404错误）
                    Log.d(TAG, "Video not found (404), treating as removed: videoId=$videoId")
                    withContext(Dispatchers.Main) {
                        handleRemovedVideo()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update video stats", e)
            }
        }
    }

    /**
     * 处理视频下架的情况
     * - 显示提示
     * - 清空该视频的缓存
     * - 从列表中移除该视频
     * - 延迟1秒后自动下滑到下一个视频
     */
    private fun handleRemovedVideo() {
        val videos = tiktokAdapter.getVideos()
        if (videos.isEmpty() || currentPosition >= videos.size) return

        val removedVideo = videos[currentPosition]
        val removedVideoId = removedVideo.videoId

        Log.d(TAG, "handleRemovedVideo: removing videoId=$removedVideoId, currentPosition=$currentPosition")

        // 显示提示（深色透明居中提示）
        UnifiedToast.showCenter(this, "该视频已下架，自动切换下一条视频", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)

        // 延迟1秒后再切换到下一个视频
        Handler(Looper.getMainLooper()).postDelayed({
            // 清空该视频的缓存
            videoCacheManager.clearVideoCache(removedVideoId.toString())

            // 从列表中移除该视频
            tiktokAdapter.removeVideo(currentPosition)

            // 更新本地视频列表的引用
            val newVideos = tiktokAdapter.getVideos()

            if (newVideos.isEmpty()) {
                // 没有视频了，尝试重新加载或显示空状态
                Log.d(TAG, "No more videos after removal")
                return@postDelayed
            }

            // 调整当前位置，确保不会超出范围
            if (currentPosition >= newVideos.size) {
                currentPosition = newVideos.size - 1
            }

            // 通知ViewPager切换到下一个位置
            videoViewPager.setCurrentItem(currentPosition, true)

            // 确保视频从头开始播放
            videoViewPager.post {
                startPlay(currentPosition)
            }

            // 重新预加载视频
            if (currentPosition < newVideos.size) {
                preloadMoreVideos(currentPosition)
            }
        }, 1000) // 延迟1秒
    }

    /**
     * 启动视频预加载
     */
    private fun startVideoPreload(videoList: MutableList<Video>) {
        
        // 预加载前3个视频（包括当前播放的）
        val preloadCount = minOf(3, videoList.size)
        for (i in 0 until preloadCount) {
            val video = videoList[i]
            videoCacheManager.preloadVideo(video)
        }
    }
    
    /**
     * 预加载更多视频
     */
    private fun preloadMoreVideos(currentPosition: Int) {
        val videoList = tiktokAdapter.getVideos()
        Log.d(TAG, "预加载更多视频，当前位置: $currentPosition")
        
        // 预加载当前位置后面的2个视频
        val preloadCount = minOf(2, videoList.size - currentPosition - 1)
        for (i in 1..preloadCount) {
            val targetPosition = currentPosition + i
            if (targetPosition < videoList.size) {
                val video = videoList[targetPosition]
                videoCacheManager.preloadVideo(video)
            }
        }
        
        // 检查缓存状态
        checkCacheStatus(videoList)
    }
    
    /**
     * 检查缓存状态
     */
    private fun checkCacheStatus(videoList: List<Video>) {
        val cachedCount = videoList.count { video ->
            videoCacheManager.getCachedVideo(video.videoId.toString()) != null
        }
        Log.d(TAG, "缓存状态: $cachedCount/${videoList.size} 个视频已缓存")
    }
    
    
    /**
     * 设置顶部导航栏
     */
    private fun setupTopNavigation() {
        // 设置菜单按钮点击事件 —— 打开左侧侧滑菜单
        btnMenu.setOnClickListener {
            try {
                // 查找左侧菜单相关视图
                val leftMenuContainer = findViewById<android.widget.FrameLayout?>(R.id.leftSideMenuContainer)
                val leftPanel = findViewById<android.view.View?>(R.id.leftSideMenuPanel)
                val leftScrim = findViewById<android.view.View?>(R.id.leftSideMenuScrim)

                // 显示覆盖层与遮罩，滑入面板
                leftMenuContainer?.visibility = android.view.View.VISIBLE
                leftScrim?.animate()?.alpha(1f)?.setDuration(220)?.start()
                leftPanel?.animate()?.translationX(0f)?.setDuration(280)?.start()

                // 计算面板宽度（若尚未测量则使用 300dp 作为回退）
                val density = resources.displayMetrics.density
                val fallbackPx = (300 * density)
                val panelWidthPx = leftPanel?.width?.takeIf { it > 0 }?.toFloat() ?: fallbackPx

                // 将页面与底部导航向右位移，露出侧滑面板（与右侧菜单逻辑对称）
                val bottomNav = findViewById<android.view.View>(R.id.bottomNavigationView)
                val pageContainer = findViewById<android.view.View>(R.id.pageContainer)
                bottomNav?.animate()?.translationX(panelWidthPx)?.setDuration(280)?.start()
                pageContainer?.animate()?.translationX(panelWidthPx)?.setDuration(280)?.start()

                // 点击遮罩时隐藏菜单（收起动画）
                leftScrim?.setOnClickListener {
                    try {
                        leftScrim.animate()?.alpha(0f)?.setDuration(200)?.start()
                        leftPanel?.animate()?.translationX(-panelWidthPx)?.setDuration(260)
                            ?.withEndAction { leftMenuContainer?.visibility = android.view.View.GONE }?.start()
                        bottomNav?.animate()?.translationX(0f)?.setDuration(260)?.start()
                        pageContainer?.animate()?.translationX(0f)?.setDuration(260)?.start()
                    } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
        }

        // 绑定左侧侧滑面板内“扫一扫”按钮，打开 ScanQrActivity
        try {
            val leftBtnScan = findViewById<android.view.View?>(R.id.leftBtnScan)
            leftBtnScan?.setOnClickListener {
                try {
                    val intent = Intent(this, ScanQrActivity::class.java)
                    startActivity(intent)
                } catch (e: Exception) {
                    showToast("无法打开扫一扫")
                }
            }
        } catch (_: Exception) {}

        // 绑定"观看历史"按钮
        try {
            val btnWatchHistory = findViewById<android.view.View?>(R.id.btnWatchHistory)
            btnWatchHistory?.setOnClickListener {
                openWatchHistory()
            }
        } catch (_: Exception) {}

        // 绑定顶部"观看历史"按钮
        try {
            val btnWatchHistoryTop = findViewById<android.view.View?>(R.id.btnWatchHistoryTop)
            btnWatchHistoryTop?.setOnClickListener {
                openWatchHistory()
            }
        } catch (_: Exception) {}

        // 绑定功能列表中的"观看历史"按钮
        try {
            val btnWatchHistoryList = findViewById<android.view.View?>(R.id.btnWatchHistoryList)
            btnWatchHistoryList?.setOnClickListener {
                openWatchHistory()
            }
        } catch (_: Exception) {}

        // 绑定"常访的人"按钮
        try {
            val visitedUsersContainer = findViewById<android.view.View?>(R.id.visitedUsersContainer)
            visitedUsersContainer?.setOnClickListener {
                openVisitedUsers()
            }
        } catch (_: Exception) {}

        // 绑定"黑名单"按钮
        try {
            val blacklistContainer = findViewById<android.view.View?>(R.id.blacklistContainer)
            blacklistContainer?.setOnClickListener {
                openBlacklist()
            }
        } catch (_: Exception) {}

        // 绑定"我的订单"按钮
        try {
            val btnMyOrder = findViewById<android.view.View?>(R.id.btnMyOrder)
            btnMyOrder?.setOnClickListener {
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val token = prefs.getString("user_token", null)
                val userId = token?.let {
                    try {
                        JwtUtils.getUserIdFromToken(it)
                    } catch (e: Exception) {
                        0L
                    }
                } ?: 0L

                if (userId <= 0) {
                    UnifiedToast.showCenter(this, "请先登录", ColorTheme.DARK_TRANSPARENT)
                    return@setOnClickListener
                }

                val intent = Intent(this, OrderListActivity::class.java)
                startActivity(intent)
            }
        } catch (_: Exception) {}

        // 绑定"我的订单"底部按钮
        try {
            val btnMyOrderBottom = findViewById<android.view.View?>(R.id.btnMyOrderBottom)
            btnMyOrderBottom?.setOnClickListener {
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val token = prefs.getString("user_token", null)
                val userId = token?.let {
                    try {
                        JwtUtils.getUserIdFromToken(it)
                    } catch (e: Exception) {
                        0L
                    }
                } ?: 0L

                if (userId <= 0) {
                    UnifiedToast.showCenter(this, "请先登录", ColorTheme.DARK_TRANSPARENT)
                    return@setOnClickListener
                }

                val intent = Intent(this, OrderListActivity::class.java)
                startActivity(intent)
            }
        } catch (_: Exception) {}

        // 绑定"优惠券"底部按钮
        try {
            val btnCouponBottom = findViewById<android.view.View?>(R.id.btnCouponBottom)
            btnCouponBottom?.setOnClickListener {
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val token = prefs.getString("user_token", null)
                val userId = token?.let {
                    try {
                        JwtUtils.getUserIdFromToken(it)
                    } catch (e: Exception) {
                        0L
                    }
                } ?: 0L

                if (userId <= 0) {
                    UnifiedToast.showCenter(this, "请先登录", ColorTheme.DARK_TRANSPARENT)
                    return@setOnClickListener
                }

                val intent = Intent(this, CouponActivity::class.java)
                startActivity(intent)
            }
        } catch (_: Exception) {}

        // 绑定"优惠卷大厅"按钮
        try {
            val btnCouponHall = findViewById<android.view.View?>(R.id.btnCouponHall)
            btnCouponHall?.setOnClickListener {
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val token = prefs.getString("user_token", null)
                val userId = token?.let {
                    try {
                        JwtUtils.getUserIdFromToken(it)
                    } catch (e: Exception) {
                        0L
                    }
                } ?: 0L

                if (userId <= 0) {
                    UnifiedToast.showCenter(this, "请先登录", ColorTheme.DARK_TRANSPARENT)
                    return@setOnClickListener
                }

                val intent = Intent(this, CouponHallActivity::class.java)
                startActivity(intent)
            }
        } catch (_: Exception) {}

        // 绑定"我的订单"列表项按钮
        try {
            val btnMyOrderList = findViewById<android.view.View?>(R.id.btnMyOrderList)
            btnMyOrderList?.setOnClickListener {
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val token = prefs.getString("user_token", null)
                val userId = token?.let {
                    try {
                        JwtUtils.getUserIdFromToken(it)
                    } catch (e: Exception) {
                        0L
                    }
                } ?: 0L

                if (userId <= 0) {
                    UnifiedToast.showCenter(this, "请先登录", ColorTheme.DARK_TRANSPARENT)
                    return@setOnClickListener
                }

                val intent = Intent(this, OrderListActivity::class.java)
                startActivity(intent)
            }
        } catch (_: Exception) {}

        // 设置搜索按钮点击事件
        btnSearch.setOnClickListener {
            val intent = Intent(this, SearchActivity::class.java)
            startActivity(intent)
        }

        // 设置消息页面添加按钮点击事件 - 显示下拉菜单
        btnAddMessage.setOnClickListener {
            android.util.Log.d("MainActivity", "btnAddMessage clicked, visibility: ${messagesContainer.visibility}")
            showAddMessagePopup(it)
        }

        // 绑定好友按钮点击事件
        try {
            val btnVisitor = findViewById<android.view.View?>(R.id.btnVisitor)
            btnVisitor?.setOnClickListener {
                val intent = Intent(this, FriendsActivity::class.java)
                startActivity(intent)
            }
        } catch (_: Exception) {}
        
        // 设置标签页点击事件
        val tabs = listOf(tabRecommend, tabFollow, tabShop, tabHot)
        val tabNames = listOf("推荐", "关注", "商城", "热点")

        // 使用类级别的选择函数更新样式（在下面定义）

        tabs.forEachIndexed { index, tab ->
            tab.setOnClickListener {
                // 更新顶部标签选中状态（包括字体粗细）
                updateTopTabSelection(index)
                when (index) {
                    0 -> {
                        // 推荐 -> 清空当前视频列表并重新请求推荐视频
                        refreshRecommendVideos()
                    }
                    1 -> {
                        // 关注 -> 获取关注用户的视频
                        fetchFollowingVideos()
                    }
                    2 -> {
                        // 商城 -> 显示商城并同步底部导航
                        showMallFragment()
                        bottomNavigationView.selectedItemId = R.id.nav_mall
                    }
                    3 -> {
                        // 热点 -> 获取热门视频
                        fetchHotVideos()
                    }
                    else -> {
                        showToast("切换到${tabNames[index]}页面")
                    }
                }
            }
        }

        // 默认选中推荐标签（通过统一方法设置，包含加粗）
        tabRecommend.post { updateTopTabSelection(0) }
    }

    /**
     * 切换到指定的Feed类型
     * 1. 保存当前播放位置
     * 2. 切换到新的Feed类型
     * 3. 恢复新Feed类型的视频列表和播放位置
     */
    private fun switchToFeedType(feedType: FeedType) {
        // 保存当前播放位置
        saveCurrentPosition()

        // 更新当前Feed类型
        currentFeedType = feedType

        // 根据feedType确定tab索引
        val tabIndex = when (feedType) {
            FeedType.RECOMMEND -> 0
            FeedType.FOLLOWING -> 1
            FeedType.HOT -> 3
        }

        // 确保在首页容器显示视频（这会触发底部导航的回调）
        switchToTab(MainTab.HOME)
        bottomNavigationView.selectedItemId = R.id.nav_home

        // 底部导航回调会重置tab选中状态，所以在设置selectedItemId之后再次设置正确的tab选中状态
        updateTopTabSelection(tabIndex)

        // 获取对应Feed类型的视频列表
        val videos = when (feedType) {
            FeedType.RECOMMEND -> recommendVideos
            FeedType.FOLLOWING -> followingVideos
            FeedType.HOT -> hotVideos
        }

        // 获取对应Feed类型的播放位置
        val position = when (feedType) {
            FeedType.RECOMMEND -> recommendCurrentPosition
            FeedType.FOLLOWING -> followingCurrentPosition
            FeedType.HOT -> hotCurrentPosition
        }

        // 添加淡入淡出动画效果
        videoViewPager.animate()
            .alpha(0f)
            .setDuration(150)
            .withEndAction {
                // 设置适配器并播放
                if (videos.isNotEmpty()) {
                    setupAdapterWithVideosAndPlay(videos, position)
                } else {
                    setupAdapterWithVideosAndPlay(mutableListOf(), 0)
                }

                // 淡入动画
                videoViewPager.alpha = 0f
                videoViewPager.animate()
                    .alpha(1f)
                    .setDuration(150)
                    .start()
            }
            .start()
    }

    /**
     * 保存当前Feed类型的播放位置
     */
    private fun saveCurrentPosition() {
        when (currentFeedType) {
            FeedType.RECOMMEND -> recommendCurrentPosition = currentPosition
            FeedType.FOLLOWING -> followingCurrentPosition = currentPosition
            FeedType.HOT -> hotCurrentPosition = currentPosition
        }
    }

    /**
     * 设置适配器并从指定位置开始播放
     */
    private fun setupAdapterWithVideosAndPlay(videoList: MutableList<Video>, playPosition: Int) {
        // 创建TikTok适配器
        tiktokAdapter = TiktokAdapter(this, videoList,
            onCommentClickCallback = { video ->
                showCommentBottomSheet(video)
            },
            onAvatarClickCallback = { video ->
                pauseAllVideos()
                tiktokAdapter.pauseAllVideos(viewPagerRecyclerView)
                isStartingOtherActivity = true
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    val author = video.author
                    if (author != null) {
                        val intent = Intent(this@MainActivity, UserProfileActivity::class.java).apply {
                            putExtra("userId", author.userId)
                            putExtra("username", author.username ?: "")
                            putExtra("nickname", author.nickname ?: "")
                            putExtra("avatar", author.avatar ?: "")
                        }
                        startActivity(intent)
                    }
                }, 100)
            },
            onShareClickCallback = { video ->
                showShareBottomSheet(video)
            },
            onLoginRequiredCallback = {
                UnifiedToast.showCenter(this, "请先登录后再进行操作", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                val intent = Intent(this, LoginActivity::class.java)
                startActivity(intent)
            },
            onReportClickCallback = { video ->
                showReportDialog(video)
            }
        )
        videoViewPager.adapter = tiktokAdapter
        setupViewPager()

        // 根据是否有视频显示/隐藏空状态提示
        if (videoList.isEmpty()) {
            noVideoTipContainer.visibility = View.VISIBLE
            noVideoTipText.text = "暂无可播放视频"
            // 隐藏视频进度条
            videoProgressBar.visibility = View.GONE
        } else {
            noVideoTipContainer.visibility = View.GONE
            videoProgressBar.visibility = View.VISIBLE
        }

        // 延迟播放指定位置的视频
        videoViewPager.post {
            videoViewPager.postDelayed({
                if (videoList.isNotEmpty()) {
                    val targetPosition = playPosition.coerceIn(0, videoList.size - 1)
                    videoViewPager.setCurrentItem(targetPosition, false)
                    startPlay(targetPosition)
                    startVideoPreload(videoList)
                    startVideoStatsUpdate()
                }
            }, 100)
        }
    }
    
    /**
     * 设置底部导航栏
     */
    private fun setupBottomNavigation() {
        // 保存原始首页标题
        originalHomeTitle = bottomNavigationView.menu.findItem(R.id.nav_home)?.title?.toString() ?: "首页"

        // 设置默认选中首页
        bottomNavigationView.selectedItemId = R.id.nav_home

        // 禁用波纹效果
        bottomNavigationView.itemRippleColor = null

        // 禁用颜色过渡动画，立即应用颜色变化
        bottomNavigationView.itemIconTintList = null
        bottomNavigationView.itemTextColor = null
        // 重新设置颜色状态列表，禁用动画
        bottomNavigationView.itemIconTintList = ContextCompat.getColorStateList(this, R.color.bottom_nav_item_color)
        bottomNavigationView.itemTextColor = ContextCompat.getColorStateList(this, R.color.bottom_nav_item_color)

        // 设置导航栏点击监听 - 禁用默认动画，立即切换状态
        bottomNavigationView.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    switchToTab(MainTab.HOME)
                    // 同步顶部导航栏选中推荐标签（包含加粗）
                    updateTopTabSelection(0)
                    true
                }
                R.id.nav_mall -> {
                    // 切换到商城 Fragment（保留顶部/底部导航）
                    showMallFragment()
                    // 同步顶部导航栏选中商城标签（包含加粗）- 商城是索引2
                    updateTopTabSelection(2)
                    true
                }
                R.id.nav_add -> {
                    // 跳转到视频发布页面
                    try {
                        val intent = Intent(this, VideoUploadActivity::class.java)
                        startActivityForResult(intent, REQUEST_CODE_VIDEO_UPLOAD)
                    } catch (e: Exception) {
                        showToast("无法打开发布页面")
                    }
                    false
                }
                R.id.nav_messages -> {
                    // 如果已登录，切换到消息页；否则跳转到登录页且不要改变底部导航的选中状态（返回 false）
                    if (isUserLoggedIn()) {
                        switchToTab(MainTab.MESSAGES)
                        true
                    } else {
                        try {
                            val intent = Intent(this, LoginActivity::class.java)
                            startActivity(intent)
                        } catch (e: Exception) {
                            showToast("无法打开登录页面")
                        }
                        false
                    }
                }
                R.id.nav_profile -> {
                    // 如果已登录，切换到个人页并选中；否则跳转到登录页且不要改变底部导航的选中状态（返回 false）
                    if (isUserLoggedIn()) {
                        switchToTab(MainTab.PROFILE)
                        true
                    } else {
                        try {
                            val intent = Intent(this, LoginActivity::class.java)
                            // 明确指定默认显示手机号验证码登录页面
                            intent.putExtra("default_login_mode", "phone")
                            startActivity(intent)
                        } catch (e: Exception) {
                            showToast("无法打开登录页面")
                        }
                        false
                    }
                }
                else -> false
            }
        }

        // 禁用长按提示文本
        disableBottomNavigationTooltips()

        // 调整发布按钮图标尺寸，让加号按钮更醒目
        bottomNavigationView.post {
            enlargeAddButtonIcon()
            // bottom navigation font is applied by styles XML referencing @font/douyin_sans_bold
        }
    }

    /**
     * 禁用底部导航栏的长按提示文本
     */
    private fun disableBottomNavigationTooltips() {
        try {
            val menuView = bottomNavigationView.getChildAt(0) as? com.google.android.material.bottomnavigation.BottomNavigationMenuView
            menuView?.let { menu ->
                for (i in 0 until menu.childCount) {
                    val itemView = menu.getChildAt(i) as? com.google.android.material.bottomnavigation.BottomNavigationItemView
                    itemView?.setTooltipText(null)
                }
            }
        } catch (e: Exception) {
            // 忽略异常，确保应用不会崩溃
        }
    }

    private fun showMallFragment() {
        // 如果已经在商城 tab，什么都不用做
        if (currentTab == MainTab.MALL) return

        // 确保顶部导航栏在商城页面是可见的
        val topNavigationBar = findViewById<View>(R.id.topNavigationBar)
        topNavigationBar.visibility = View.VISIBLE

        // 隐藏首页的播放相关视图
        homeContainer.visibility = View.GONE
        messagesContainer.visibility = View.GONE
        profileContainer.visibility = View.GONE

        // 显示 mallContainer 并加载 Fragment
        val mallContainer = findViewById<View>(R.id.mallContainer)
        mallContainer.visibility = View.VISIBLE

        // mallContainer 的定位由 XML 控制（在 Activity 布局中使用 layout_below），
        // 只显示容器并加载 Fragment；状态栏外观由 MainActivity 统一处理。

        // 替换 fragment
        try {
            val fragment = supportFragmentManager.findFragmentById(R.id.mallContainer) as? MallFragment
                ?: MallFragment()
            supportFragmentManager.beginTransaction()
                .replace(R.id.mallContainer, fragment)
                .commitAllowingStateLoss()
        } catch (e: Exception) {
            showToast("无法打开商城")
        }

        // 更新状态
        currentTab = MainTab.MALL
        videoProgressBar.visibility = View.GONE
        videoTimeDisplay.visibility = View.GONE
        pauseAllVideos()
        // 保持底部导航选中 mall
        bottomNavigationView.selectedItemId = R.id.nav_mall
        // 切换为商城亮色主题（状态栏/导航/图标）
        applyMallLightTheme()

        // 在 Fragment 加载后应用商城主题（一次调用），状态栏由 setStatusBarAppearance 统一设置
        window.decorView.post {
            try { applyMallLightTheme() } catch (_: Exception) {}
        }
    }

    private fun applyMallLightTheme() {
        // 让状态栏颜色与顶部导航颜色一致（使用 same resource）
        val navColor = ContextCompat.getColor(this, R.color.background_light)
        setStatusBarAppearance(lightBackground = true, color = navColor)
        try { window.setBackgroundDrawableResource(R.color.background_light) } catch (_: Exception) {}
        // 状态栏白色兜底：在根 content 上添加一个高度等于状态栏高度的白色 scrim，覆盖在最上层
        // 注意：scrim只覆盖状态栏区域，不影响顶部导航栏的显示
        try {
            val root = findViewById<android.view.ViewGroup>(android.R.id.content)
            val tag = "status_bar_scrim"
            var scrim = root?.findViewWithTag<View>(tag)
            val statusBarH = getStatusBarHeight()
            if (root != null) {
                if (scrim == null) {
                    scrim = View(this).apply {
                        this.tag = tag
                        setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.background_light))
                        elevation = 0f
                    }
                    // 使用绝对定位参数，确保scrim只在状态栏区域，不覆盖导航栏
                    val params = android.widget.FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        statusBarH
                    ).apply {
                        topMargin = 0
                        leftMargin = 0
                        rightMargin = 0
                        bottomMargin = 0
                        gravity = android.view.Gravity.TOP
                    }
                    root.addView(scrim, params)
                } else {
                    scrim.setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.background_light))
                    scrim.elevation = 0f
                    // 确保参数正确设置
                    val params = scrim.layoutParams as? android.widget.FrameLayout.LayoutParams
                    params?.height = statusBarH
                    params?.topMargin = 0
                    params?.gravity = android.view.Gravity.TOP
                    scrim.layoutParams = params
                    scrim.requestLayout()
                }
            }
        } catch (_: Exception) {}

        // 顶部/底部导航栏样式
        val topNav = findViewById<View>(R.id.topNavigationBar)
        topNav?.setBackgroundColor(ContextCompat.getColor(this, R.color.background_light))
        // 去掉分割阴影，确保与状态栏颜色无缝衔接
        try {
            topNav?.elevation = 0f
            topNav?.translationZ = 0f
            topNav?.outlineProvider = null
        } catch (_: Exception) {}
        // 移除固定的颜色设置，让选中状态决定颜色
        // tabRecommend.setTextColor(lightTabColor)
        // tabFollow.setTextColor(lightTabColor)
        // tabShop.setTextColor(lightTabColor)
        // tabHot.setTextColor(lightTabColor)
        btnMenu.setColorFilter(ContextCompat.getColor(this, R.color.text_primary))
        btnSearch.setColorFilter(ContextCompat.getColor(this, R.color.text_primary))
        bottomNavigationView.setBackgroundColor(ContextCompat.getColor(this, R.color.bottom_nav_background_light))
        // 禁用动画，立即应用颜色变化
        bottomNavigationView.itemIconTintList = null
        bottomNavigationView.itemTextColor = null
        bottomNavigationView.itemIconTintList = ContextCompat.getColorStateList(this, R.color.bottom_nav_item_color_light)
        bottomNavigationView.itemTextColor = ContextCompat.getColorStateList(this, R.color.bottom_nav_item_color_light)
        // 若存在左侧侧滑菜单，则将其调整为亮色背景 + 深色文字/图标，适配商城浅色页面
        try {
            val leftPanel = findViewById<android.view.ViewGroup?>(R.id.leftSideMenuPanel)
            val leftContainer = findViewById<android.view.View>(R.id.leftSideMenuContainer)
            if (leftPanel != null) {
                // 背景设为亮色（白色系）
                try { leftPanel.setBackgroundColor(ContextCompat.getColor(this, R.color.background_light)) } catch (_: Exception) { leftPanel.setBackgroundColor(android.graphics.Color.WHITE) }

                // 遍历子视图，将 TextView 设为深色文字，ImageView 设为深色 tint
                fun applyLightToChildren(v: android.view.View) {
                    if (v is android.view.ViewGroup) {
                        for (i in 0 until v.childCount) {
                            applyLightToChildren(v.getChildAt(i))
                        }
                    } else if (v is android.widget.TextView) {
                        try { v.setTextColor(ContextCompat.getColor(this, R.color.text_primary)) } catch (_: Exception) { v.setTextColor(android.graphics.Color.BLACK) }
                    } else if (v is android.widget.ImageView) {
                        try { v.setColorFilter(ContextCompat.getColor(this, R.color.text_primary)) } catch (_: Exception) { v.setColorFilter(android.graphics.Color.BLACK) }
                    }
                }
                applyLightToChildren(leftPanel)
            }
            // 同时确保遮罩颜色不会太暗（可视需要保留半透明）
            leftContainer?.findViewById<android.view.View>(R.id.leftSideMenuScrim)?.setBackgroundColor(android.graphics.Color.parseColor("#40FFFFFF"))
            // 将“更多功能”按钮改为浅色背景（若存在）
            try {
                val moreBtn = findViewById<android.view.View>(R.id.leftMoreFunctionsButton)
                moreBtn?.setBackgroundResource(R.drawable.bg_section_card_light)
                // 并将其文字颜色改为深色
                if (moreBtn is android.view.ViewGroup) {
                    for (i in 0 until moreBtn.childCount) {
                        val c = moreBtn.getChildAt(i)
                        if (c is android.widget.TextView) {
                            try { c.setTextColor(ContextCompat.getColor(this, R.color.text_primary)) } catch (_: Exception) { c.setTextColor(android.graphics.Color.BLACK) }
                        } else if (c is android.widget.ImageView) {
                            try { c.setColorFilter(ContextCompat.getColor(this, R.color.text_primary)) } catch (_: Exception) { c.setColorFilter(android.graphics.Color.BLACK) }
                        }
                    }
                }
            } catch (_: Exception) {}
            // 适配右侧个人面板的设置 / 扫一扫 按钮为浅色（若存在）
            try {
                val profileBtnScan = findViewById<android.view.View>(R.id.btnScan)
                listOf(profileBtnScan).forEach { btn ->
                    btn?.setBackgroundResource(R.drawable.bg_pill_white_border)
                    if (btn is android.view.ViewGroup) {
                        for (i in 0 until btn.childCount) {
                            val c = btn.getChildAt(i)
                            if (c is android.widget.TextView) {
                                try { c.setTextColor(ContextCompat.getColor(this, R.color.text_primary)) } catch (_: Exception) { c.setTextColor(android.graphics.Color.BLACK) }
                            } else if (c is android.widget.ImageView) {
                                try { c.setColorFilter(ContextCompat.getColor(this, R.color.text_primary)) } catch (_: Exception) { c.setColorFilter(android.graphics.Color.BLACK) }
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
            // 适配左侧菜单的 扫一扫 按钮为白底有边框（若存在）
            try {
                val leftBtnScan = findViewById<android.view.View>(R.id.leftBtnScan)
                listOf(leftBtnScan).forEach { btn ->
                    btn?.setBackgroundResource(R.drawable.bg_pill_white_border)
                    if (btn is android.view.ViewGroup) {
                        for (i in 0 until btn.childCount) {
                            val c = btn.getChildAt(i)
                            if (c is android.widget.TextView) {
                                try { c.setTextColor(ContextCompat.getColor(this, R.color.text_primary)) } catch (_: Exception) { c.setTextColor(android.graphics.Color.BLACK) }
                            } else if (c is android.widget.ImageView) {
                                try { c.setColorFilter(ContextCompat.getColor(this, R.color.text_primary)) } catch (_: Exception) { c.setColorFilter(android.graphics.Color.BLACK) }
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        } catch (_: Exception) {}
    }

    private fun applyDefaultDarkTheme() {
        // 使用统一接口设置透明/深色状态栏（白色图标）
        try { androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false) } catch (_: Exception) {}
        setStatusBarAppearance(lightBackground = false, color = ContextCompat.getColor(this, R.color.transparent))

        // 恢复窗口透明背景
        try { window.setBackgroundDrawableResource(android.R.color.transparent) } catch (_: Exception) {}

        // 顶部导航栏回到深色样式
        val topNav = findViewById<View>(R.id.topNavigationBar)
        topNav?.setBackgroundColor(ContextCompat.getColor(this, android.R.color.transparent))
        // 恢复导航栏的阴影效果
        try {
            topNav?.elevation = dpToPx(4).toFloat()
            topNav?.translationZ = dpToPx(4).toFloat()
        } catch (_: Exception) {}
        // 移除固定的颜色设置，让选中状态决定颜色
        // val darkTabColor = ContextCompat.getColorStateList(this, R.color.top_tab_text_color_dark)
        // tabRecommend.setTextColor(darkTabColor)
        // tabFollow.setTextColor(darkTabColor)
        // tabShop.setTextColor(darkTabColor)
        // tabHot.setTextColor(darkTabColor)
        btnMenu.setColorFilter(ContextCompat.getColor(this, R.color.white))
        btnSearch.setColorFilter(ContextCompat.getColor(this, R.color.white))

        // 底部导航栏回到深色样式
        bottomNavigationView.setBackgroundColor(ContextCompat.getColor(this, R.color.bottom_nav_background))
        // 禁用动画，立即应用颜色变化
        bottomNavigationView.itemIconTintList = null
        bottomNavigationView.itemTextColor = null
        bottomNavigationView.itemIconTintList = ContextCompat.getColorStateList(this, R.color.bottom_nav_item_color)
        bottomNavigationView.itemTextColor = ContextCompat.getColorStateList(this, R.color.bottom_nav_item_color)

        // 切换回其他页面时，移除商城容器的状态栏 padding 并恢复布局规则
        adjustMallContainerForStatusBar(false)
        // 移除商城页可能添加的白色 scrim（兜底视图），避免影响其他页面显示
        try {
            val root = findViewById<android.view.ViewGroup>(android.R.id.content)
            val tag = "status_bar_scrim"
            val scrim = root?.findViewWithTag<View>(tag)
            scrim?.let { (root as? android.view.ViewGroup)?.removeView(it) }
        } catch (_: Exception) {}
        // 若存在左侧侧滑菜单，则恢复为深色背景（原始风格）——背景色与文字/图标恢复为白色系
        try {
            val leftPanel = findViewById<android.view.ViewGroup?>(R.id.leftSideMenuPanel)
            if (leftPanel != null) {
                try { leftPanel.setBackgroundColor(ContextCompat.getColor(this, R.color.tiktok_page_bg)) } catch (_: Exception) { /* ignore */ }

                fun applyDarkToChildren(v: android.view.View) {
                    if (v is android.view.ViewGroup) {
                        for (i in 0 until v.childCount) {
                            applyDarkToChildren(v.getChildAt(i))
                        }
                    } else if (v is android.widget.TextView) {
                        try { v.setTextColor(ContextCompat.getColor(this, R.color.white)) } catch (_: Exception) { v.setTextColor(android.graphics.Color.WHITE) }
                    } else if (v is android.widget.ImageView) {
                        try { v.setColorFilter(ContextCompat.getColor(this, R.color.white)) } catch (_: Exception) { v.setColorFilter(android.graphics.Color.WHITE) }
                    }
                }
                applyDarkToChildren(leftPanel)
            }
            // 恢复“更多功能”按钮背景及颜色（若存在）
            try {
                val moreBtn = findViewById<android.view.View>(R.id.leftMoreFunctionsButton)
                moreBtn?.setBackgroundResource(R.drawable.bg_profile_button)
                if (moreBtn is android.view.ViewGroup) {
                    for (i in 0 until moreBtn.childCount) {
                        val c = moreBtn.getChildAt(i)
                        if (c is android.widget.TextView) {
                            try { c.setTextColor(ContextCompat.getColor(this, R.color.white)) } catch (_: Exception) { c.setTextColor(android.graphics.Color.WHITE) }
                        } else if (c is android.widget.ImageView) {
                            try { c.setColorFilter(ContextCompat.getColor(this, R.color.white)) } catch (_: Exception) { c.setColorFilter(android.graphics.Color.WHITE) }
                        }
                    }
                }
            } catch (_: Exception) {}
            // 恢复右侧个人面板的扫一扫 按钮为深色样式（若存在）
            try {
                val profileBtnScan = findViewById<android.view.View>(R.id.btnScan)
                listOf(profileBtnScan).forEach { btn ->
                    btn?.setBackgroundResource(R.drawable.bg_pill_add_friend)
                    if (btn is android.view.ViewGroup) {
                        for (i in 0 until btn.childCount) {
                            val c = btn.getChildAt(i)
                            if (c is android.widget.TextView) {
                                try { c.setTextColor(ContextCompat.getColor(this, R.color.white)) } catch (_: Exception) { c.setTextColor(android.graphics.Color.WHITE) }
                            } else if (c is android.widget.ImageView) {
                                try { c.setColorFilter(ContextCompat.getColor(this, R.color.white)) } catch (_: Exception) { c.setColorFilter(android.graphics.Color.WHITE) }
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
            // 恢复左侧菜单的 扫一扫 按钮为深色样式（若存在）
            try {
                val leftBtnScan = findViewById<android.view.View>(R.id.leftBtnScan)
                listOf(leftBtnScan).forEach { btn ->
                    btn?.setBackgroundResource(R.drawable.bg_pill_add_friend)
                    if (btn is android.view.ViewGroup) {
                        for (i in 0 until btn.childCount) {
                            val c = btn.getChildAt(i)
                            if (c is android.widget.TextView) {
                                try { c.setTextColor(ContextCompat.getColor(this, R.color.white)) } catch (_: Exception) { c.setTextColor(android.graphics.Color.WHITE) }
                            } else if (c is android.widget.ImageView) {
                                try { c.setColorFilter(ContextCompat.getColor(this, R.color.white)) } catch (_: Exception) { c.setColorFilter(android.graphics.Color.WHITE) }
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        } catch (_: Exception) {}
    }

    /**
     * 扩大底部导航栏加号按钮的图标尺寸
     */
    private fun enlargeAddButtonIcon() {
        val menuView = bottomNavigationView.getChildAt(0) as? BottomNavigationMenuView ?: return
        val desiredSize = dpToPx(42)
        val verticalPadding = dpToPx(2)
        val menu = bottomNavigationView.menu
        for (index in 0 until menuView.childCount) {
            val menuItem = menu.getItem(index)
            if (menuItem.itemId != R.id.nav_add) continue
            val itemView = menuView.getChildAt(index) as? BottomNavigationItemView ?: continue
            val iconView = itemView.findViewById<ImageView>(com.google.android.material.R.id.icon) ?: continue
            iconView.layoutParams = iconView.layoutParams.apply {
                width = desiredSize
                height = desiredSize
            }
            iconView.setPadding(0, verticalPadding, 0, verticalPadding)
            iconView.scaleType = ImageView.ScaleType.FIT_CENTER
            iconView.requestLayout()
            break
        }
    }
    
    /**
     * 设置进度条
     */
    private fun setupProgressBar() {
        // 设置进度条拖动监听
        videoProgressBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    // 用户拖动进度条，实时更新时间显示
                    getCurrentVideoView()?.let { videoView ->
                        val duration = videoView.getDuration()
                        // 更新 last known duration when available
                        if (duration > 0L) lastKnownDurationMs = duration
                        val useDuration = if (duration > 0L) duration else lastKnownDurationMs
                        if (useDuration > 0L) {
                            val currentPosition = (useDuration * progress / 100).toLong()
                            updateVideoTimeDisplay(currentPosition, useDuration)
                        }
                    }

                    // Debounce seek calls to avoid overwhelming the player on fast scrubs
                    pendingSeekProgress = progress
                    pendingSeekRunnable?.let { seekHandler.removeCallbacks(it) }
                    pendingSeekRunnable = Runnable {
                        val p = pendingSeekProgress
                        pendingSeekProgress = -1
                        getCurrentVideoView()?.seekToProgress(p)
                    }
                    seekHandler.postDelayed(pendingSeekRunnable!!, 150)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                // 开始拖动时显示时间、隐藏视频交互元素并暂停视频
                videoTimeDisplay.visibility = View.VISIBLE
                hideVideoInteractionElements()
                getCurrentVideoView()?.pause()
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                // 停止拖动时隐藏时间、显示视频交互元素并恢复播放
                videoTimeDisplay.visibility = View.GONE
                showVideoInteractionElements()
                // cancel any pending debounced seek and perform final seek immediately
                pendingSeekRunnable?.let { seekHandler.removeCallbacks(it) }
                if (pendingSeekProgress >= 0) {
                    getCurrentVideoView()?.seekToProgress(pendingSeekProgress)
                    pendingSeekProgress = -1
                }
                getCurrentVideoView()?.play()
            }
        })
    }

    /**
     * 更新顶部标签选中状态（选中为红色，未选中为灰色）
     */
    private fun updateTopTabSelection(index: Int) {
        val tabs = listOf(tabRecommend, tabFollow, tabShop, tabHot)

        // 获取颜色资源
        val selectedColor = ContextCompat.getColor(this, R.color.red)
        val unselectedColor = ContextCompat.getColor(this, R.color.gray_light)

        tabs.forEachIndexed { i, tv ->
            val selected = i == index
            tv.isSelected = selected
            // 直接设置颜色：选中为红色，未选中为灰色
            tv.setTextColor(if (selected) selectedColor else unselectedColor)
            // 所有标签都保持粗体
            tv.setTypeface(null, Typeface.BOLD)
            // 强制刷新视图状态
            tv.refreshDrawableState()
        }
    }

    private fun setupSocialPages() {
        // Friends page removed; initialize remaining social pages
        setupMessagesPage()
        setupProfilePage()
    }

    // Friends page removed

    private fun setupMessagesPage() {
        android.util.Log.d(TAG, "setupMessagesPage() called")
        // 从API获取真实的消息页面数据
        loadMessagePageData()

        // 初始化消息徽章
        updateMessagesBadgeFromThreads()
    }

    /**
     * 从API加载消息页面数据
     */
    private fun loadMessagePageData() {
        // 获取当前用户ID（从JWT token中解析）
        val currentUserId = getCurrentUserId()
        android.util.Log.d(TAG, "Current user ID: $currentUserId")

        if (currentUserId == null || currentUserId == 0L) {
            android.util.Log.w(TAG, "No valid current user ID found ($currentUserId), showing empty state")
            showEmptyMessageState()
            return
        }

        android.util.Log.d(TAG, "Loading message page data for user $currentUserId")

        // 初始化WebSocket连接
        initializeWebSocket(currentUserId)

        lifecycleScope.launch {
            try {
                android.util.Log.d(TAG, "Making API call to getMessagePageData")
                val response = messagePageApiService.getMessagePageData(currentUserId, limit = 15)
                android.util.Log.d(TAG, "API response received, isSuccessful: ${response.isSuccessful}")

                if (response.isSuccessful) {
                    val responseBody = response.body()
                    android.util.Log.d(TAG, "Response body: $responseBody")
                    android.util.Log.d(TAG, "Response data: ${responseBody?.data}")

                    responseBody?.data?.let { messagePageData: com.tiktok.android_app.model.MessagePageResponse ->
                        android.util.Log.d(TAG, "Processing message page data: ${messagePageData.relatedUsers.size} related users, ${messagePageData.conversations.size} conversations")
                        // 更新消息列表
                        updateMessageThreads(messagePageData)

                        // 更新好友头像区域
                        updateMessageStories(messagePageData)
                    } ?: run {
                        android.util.Log.w(TAG, "Response data is null, showing persistent UI")
                        showPersistentMessageUI(currentUserId)
                    }
                } else {
                    android.util.Log.e(TAG, "Failed to load message page data: ${response.code()} ${response.message()}")
                    android.util.Log.e(TAG, "Error body: ${response.errorBody()?.string()}")
                    // 显示持久化的顶部与互动卡片（即使后端不可用）
                    showPersistentMessageUI(currentUserId)
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Error loading message page data", e)
                // 显示持久化的顶部与互动卡片（即使发生异常）
                showPersistentMessageUI(currentUserId)
            }
        }
    }

    /**
     * 更新消息线程列表
     */
    private fun updateMessageThreads(messagePageData: com.tiktok.android_app.model.MessagePageResponse) {
        // 获取所有相关用户（有聊天记录的 + 没有聊天记录但有关注关系的）
        // 聊天用户已经包含在conversations中，这里只需要处理没有聊天记录但有关注关系的用户
        val allUserIds = messagePageData.filteredRelatedUserIds.take(15)

        // 插入“互动消息”卡片作为第一个条目
        val interactiveUser = User(
            userId = -2L,
            username = "interactive",
            nickname = "互动消息",
            avatar = "",
            gender = 0,
            birthday = "",
            signature = "",
            followCount = 0L,
            followerCount = 0L,
            videoCount = 0L,
            likeCount = 0L,
            isFollowed = false,
            createdAt = "",
            updatedAt = ""
        )

        val interactiveThread = MessageThread(
            threadId = -2L,
            user = interactiveUser,
            lastMessage = "没有新通知",
            timestamp = "",
            unreadCount = 0,
            isMuted = false,
            tag = null,
            chatStatus = "INTERACTIVE"
        )

        // 从conversations创建消息线程，并按用户ID去重（保留最新的对话）
        val conversationThreads = messagePageData.conversations
            .groupBy { it.userId } // 按用户ID分组
            .mapNotNull { (userId, threads) ->
                // 对于同一个用户，保留最新的对话（按threadId降序）
                val latestThread = threads.maxByOrNull { it.threadId } ?: return@mapNotNull null

                // 只处理有用户信息的情况
                val userInfo = messagePageData.userInfos[userId]
                if (userInfo == null) {
                    android.util.Log.w(TAG, "User info not found for user $userId, skipping conversation thread")
                    return@mapNotNull null
                }

                val user = User(
                    userId = userInfo.userId,
                    username = userInfo.username,
                    nickname = userInfo.nickname,
                    avatar = userInfo.avatar ?: "",
                    gender = 0,
                    birthday = "",
                    signature = "",
                    followCount = 0L,
                    followerCount = 0L,
                    videoCount = 0L,
                    likeCount = 0L,
                    isFollowed = false,
                    createdAt = "",
                    updatedAt = ""
                )

                MessageThread(
                    threadId = latestThread.threadId,
                    user = user,
                    lastMessage = latestThread.lastMessage,
                    timestamp = formatMessageTime(latestThread.timestamp),
                    unreadCount = latestThread.unreadCount,
                    isMuted = latestThread.isMuted,
                    tag = getUserRelationTag(messagePageData, latestThread.userId),
                    chatStatus = latestThread.chatStatus,
                    isRejectInitiator = latestThread.isRejectInitiator,
                    isBlockInitiator = latestThread.isBlockInitiator
                )
            }

        // 处理没有聊天记录但有关注关系的用户
        // filteredRelatedUserIds已经去重，只包含应该显示但没有聊天记录的用户
        val additionalThreads = messagePageData.filteredRelatedUserIds
            .filter { userId -> !messagePageData.conversations.any { it.userId == userId } }
            .take(15 - conversationThreads.size)
            .mapNotNull { userId ->
                val userInfo = messagePageData.userInfos[userId] ?: return@mapNotNull null

                val user = User(
                    userId = userInfo.userId,
                    username = userInfo.username,
                    nickname = userInfo.nickname,
                    avatar = userInfo.avatar ?: "",
                    gender = 0,
                    birthday = "",
                    signature = "",
                    followCount = 0L,
                    followerCount = 0L,
                    videoCount = 0L,
                    likeCount = 0L,
                    isFollowed = false,
                    createdAt = "",
                    updatedAt = ""
                )

                MessageThread(
                    threadId = userId,
                    user = user,
                    lastMessage = "还没有聊天记录",
                    timestamp = "",
                    unreadCount = 0,
                    isMuted = false,
                    tag = getUserRelationTag(messagePageData, userId),
                    chatStatus = getDefaultChatStatus(messagePageData, userId)
                )
            }

        val messageThreads = conversationThreads + additionalThreads

        // 将互动消息卡片放在最前面
        val finalThreads = listOf(interactiveThread) + messageThreads
        messageThreadAdapter = MessageThreadAdapter(finalThreads)
        messagesRecyclerView.layoutManager = LinearLayoutManager(this)
        if (messagesRecyclerView.itemDecorationCount == 0) {
            messagesRecyclerView.addItemDecoration(SpacingItemDecoration(dpToPx(0)))
        }

        // 保存当前的消息线程数据
        currentMessageThreads = finalThreads.toMutableList()

        // 调试日志：检查消息线程数据
        android.util.Log.d(TAG, "=== DEBUG MESSAGE THREADS ===")
        android.util.Log.d(TAG, "conversationThreads size: ${conversationThreads.size}")
        conversationThreads.forEachIndexed { index, thread ->
            android.util.Log.d(TAG, "conversationThread[$index]: userId=${thread.user.userId}, lastMessage=${thread.lastMessage}, unreadCount=${thread.unreadCount}")
        }
        android.util.Log.d(TAG, "additionalThreads size: ${additionalThreads.size}")
        android.util.Log.d(TAG, "interactiveThread: unreadCount=${interactiveThread.unreadCount}")
        android.util.Log.d(TAG, "finalThreads size: ${finalThreads.size}")
        finalThreads.forEachIndexed { index, thread ->
            android.util.Log.d(TAG, "finalThread[$index]: threadId=${thread.threadId}, userId=${thread.user.userId}, lastMessage=${thread.lastMessage}, unreadCount=${thread.unreadCount}")
        }
        android.util.Log.d(TAG, "=== END DEBUG MESSAGE THREADS ===")

        // 更新底部导航栏的消息未读总数
        updateMessagesBadge(finalThreads)
        messagesRecyclerView.adapter = messageThreadAdapter
    }

    /**
     * 获取默认聊天状态
     */
    private fun getDefaultChatStatus(messagePageData: com.tiktok.android_app.model.MessagePageResponse, userId: Long): String {
        // 对于还没有聊天记录的用户，不应该显示确认按钮
        // 只有当对方真正发送了消息（数据库中有PENDING状态）时，才显示确认按钮
        // 所以对于没有聊天记录的用户，默认都是CONFIRMED状态，表示可以正常发起聊天

        return when {
            // 互相关注用户显示特殊状态
            messagePageData.relatedUsers["mutual"]?.contains(userId) == true -> "MUTUAL"
            // 其他情况都默认已确认，可以正常聊天
            else -> "CONFIRMED"
        }
    }

    /**
     * 立即更新指定消息线程的未读计数
     */
    private fun updateUnreadCountForThread(otherUserId: Long, updatedCount: Int) {
        try {
            // 查找对应的消息线程
            val threadIndex = currentMessageThreads.indexOfFirst { it.user.userId == otherUserId }
            if (threadIndex != -1) {
                val currentThread = currentMessageThreads[threadIndex]
                val newUnreadCount = maxOf(0, currentThread.unreadCount - updatedCount)

                // 创建更新后的线程对象
                val updatedThread = currentThread.copy(unreadCount = newUnreadCount)

                // 更新列表
                currentMessageThreads[threadIndex] = updatedThread

                // 刷新Adapter
                runOnUiThread {
                    messageThreadAdapter.updateThreads(currentMessageThreads)
                }

                // 更新底部导航栏徽章
                updateMessagesBadge(currentMessageThreads)

                android.util.Log.d(TAG, "Updated unread count for thread $otherUserId: ${currentThread.unreadCount} -> $newUnreadCount")
            } else {
                android.util.Log.w(TAG, "Message thread not found for user $otherUserId")
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to update unread count for thread $otherUserId", e)
        }
    }

    /**
     * 从当前保存的消息线程数据更新底部导航栏消息项的未读徽章
     */
    private fun updateMessagesBadgeFromThreads() {
        if (currentMessageThreads.isNotEmpty()) {
            updateMessagesBadge(currentMessageThreads)
        } else {
            android.util.Log.d(TAG, "No cached message threads available for badge update")
        }
    }

    /**
     * 更新底部导航栏消息项的未读徽章
     */
    private fun updateMessagesBadge(threads: List<MessageThread>) {
        try {
            // 计算所有消息线程的未读总数（排除互动消息卡片）
            val totalUnread = threads.filter { it.threadId != -2L }.sumOf { it.unreadCount }

            // 获取底部导航栏的消息菜单项视图
            val menuView = bottomNavigationView.getChildAt(0) as? BottomNavigationMenuView
            val messagesItemView = menuView?.let { navMenuView ->
                // 找到消息项的索引
                val menu = bottomNavigationView.menu
                for (i in 0 until menu.size()) {
                    if (menu.getItem(i).itemId == R.id.nav_messages) {
                        return@let navMenuView.getChildAt(i) as? BottomNavigationItemView
                    }
                }
                null
            }

            messagesItemView?.let { itemView ->
                // 获取或创建自定义的徽章TextView
                var badgeTextView = itemView.findViewById<TextView>(R.id.messages_badge)

                if (totalUnread > 0) {
                    if (badgeTextView == null) {
                        // 创建徽章TextView
                        badgeTextView = TextView(this).apply {
                            id = R.id.messages_badge
                            textSize = 10f
                            setTextColor(ContextCompat.getColor(context, android.R.color.white))
                            setBackgroundResource(R.drawable.bg_unread_badge)
                            gravity = android.view.Gravity.CENTER
                            setPadding(dpToPx(6), dpToPx(2), dpToPx(6), dpToPx(2))

                            // 设置布局参数
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                                FrameLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                gravity = android.view.Gravity.TOP or android.view.Gravity.END
                                setMargins(0, dpToPx(2), dpToPx(10), 0)
                            }
                        }

                        // 将徽章添加到BottomNavigationItemView
                        (itemView as? android.view.ViewGroup)?.addView(badgeTextView)
                    }

                    // 设置未读数量
                    badgeTextView.text = if (totalUnread > 99) "99+" else totalUnread.toString()
                    badgeTextView.visibility = View.VISIBLE
                } else {
                    // 隐藏徽章
                    badgeTextView?.visibility = View.GONE
                }
            }

            android.util.Log.d(TAG, "Updated messages badge with total unread count: $totalUnread")
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to update messages badge", e)
        }
    }

    /**
     * 更新消息页面的好友头像区域
     */
    private fun updateMessageStories(messagePageData: com.tiktok.android_app.model.MessagePageResponse) {
        // 获取当前用户ID
        val currentUserId = getCurrentUserId() ?: return

        messageStoriesContainer.removeAllViews()
        // 确保水平滚动容器可见（防止之前被隐藏）
        try {
            val scroll = findViewById<HorizontalScrollView?>(R.id.messageStoriesScroll)
            scroll?.visibility = View.VISIBLE
        } catch (_: Exception) {}

        android.util.Log.d(TAG, "updateMessageStories called - relatedUsers=${messagePageData.relatedUsers.size}, conversations=${messagePageData.conversations.size}")

        // 使用filteredRelatedUserIds，最多15个，按最新聊天时间排序
        val userIdsToShow = messagePageData.filteredRelatedUserIds.take(15)
        android.util.Log.d(TAG, "Users to show: $userIdsToShow")
        android.util.Log.d(TAG, "Available userInfos: ${messagePageData.userInfos.keys}")

        // 备注：之前使用 messageStoriesStaticContainer 来保证"发日常 / 状态设置"区域可见
        // 现在已将"发日常"移除，状态设置为静态布局的一部分，无需在代码中查找该 id
        // 保留此处注释以便将来如需动态控制可再恢复相应逻辑

        // 如果没有关注/相关用户，水平区域只显示状态设置（静态布局已就绪）
        if (userIdsToShow.isEmpty()) {
            android.util.Log.d(TAG, "No users to show in stories")
            return
        }

        userIdsToShow.forEach { userId ->
            // 只使用API返回的真实用户信息
            val userInfo = messagePageData.userInfos[userId]
            if (userInfo != null) {
                android.util.Log.d(TAG, "Rendering avatar for user $userId: ${userInfo.nickname}, avatar: ${userInfo.avatar}")
                val displayUser = User(
                    userId = userInfo.userId,
                    username = userInfo.username,
                    nickname = userInfo.nickname,
                    avatar = userInfo.avatar ?: "", // 头像URL，如果为null则使用空字符串，让ImageLoader处理
                    gender = 0,
                    birthday = "",
                    signature = "",
                    followCount = 0L,
                    followerCount = 0L,
                    videoCount = 0L,
                    likeCount = 0L,
                    isFollowed = false,
                    createdAt = "",
                    updatedAt = ""
                )
                android.util.Log.d(TAG, "Creating display user for $userId: nickname=${userInfo.nickname}, avatar='${userInfo.avatar}'")

                val container = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                    val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    lp.marginEnd = dpToPx(20)
                    layoutParams = lp
                }

                val avatar = CircleImageView(this).apply {
                    val size = dpToPx(48)
                    layoutParams = LinearLayout.LayoutParams(size, size)
                    ImageLoader.loadCircleImageOptimized(this@MainActivity, displayUser.avatar ?: "", this)

                    // 为头像添加点击事件，跳转到聊天页面
                    setOnClickListener {
                        try {
                            // 根据用户ID查找聊天状态，默认为CONFIRMED
                            // 首先检查conversations中是否有对应的聊天记录
                            val conversation = messagePageData.conversations.find { conv ->
                                conv.userId == displayUser.userId
                            }
                            val chatStatus = conversation?.chatStatus ?: "CONFIRMED"
                            val isRejectInitiator = conversation?.isRejectInitiator ?: false
                            val isBlockInitiator = conversation?.isBlockInitiator ?: false

                            val intent = Intent(this@MainActivity, ChatActivity::class.java)
                            intent.putExtra("otherUserId", displayUser.userId)
                            intent.putExtra("otherUserName", displayUser.nickname)
                            intent.putExtra("otherUserAvatar", displayUser.avatar ?: "")
                            intent.putExtra("chatStatus", chatStatus)
                            intent.putExtra("isRejectInitiator", isRejectInitiator)
                            intent.putExtra("isBlockInitiator", isBlockInitiator)
                            startActivity(intent)
                        } catch (e: Exception) {
                            android.util.Log.e(TAG, "跳转聊天页面失败", e)
                        }
                    }
                }

                val label = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    text = displayUser.nickname
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.white))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(0, dpToPx(6), 0, 0)
                    maxWidth = dpToPx(60)
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    maxLines = 1
                }

                container.addView(avatar)
                container.addView(label)
                messageStoriesContainer.addView(container)
            } else {
                android.util.Log.w(TAG, "User info not found for user $userId, skipping avatar rendering")
            }
        }
    }

    /**
     * 获取用户关系标签
     */
    private fun getUserRelationTag(messagePageData: com.tiktok.android_app.model.MessagePageResponse, userId: Long): String? {
        return when {
            messagePageData.relatedUsers["mutual"]?.contains(userId) == true -> "互关"
            messagePageData.relatedUsers["following"]?.contains(userId) == true -> "关注"
            messagePageData.relatedUsers["followers"]?.contains(userId) == true -> "粉丝"
            else -> null
        }
    }

    /**
     * 格式化消息时间
     */
    private fun formatMessageTime(createdAt: String): String {
        // 更稳健的时间解析：支持多种后端格式，比如 "2026-01-13T20:02:01",
        // "2026-01-13 20:02:01", 带毫秒或不带 Z 的情况等。
        return try {
            val dateTime = parseToLocalDateTime(createdAt) ?: return "刚刚"
            val now = java.time.LocalDateTime.now()
            val duration = java.time.Duration.between(dateTime, now)

            when {
                duration.toMinutes() < 1 -> "刚刚"
                duration.toHours() < 1 -> "${duration.toMinutes()}分钟前"
                duration.toDays() < 1 -> "${duration.toHours()}小时前"
                duration.toDays() < 7 -> "${duration.toDays()}天前"
                else -> dateTime.format(java.time.format.DateTimeFormatter.ofPattern("MM/dd"))
            }
        } catch (e: Exception) {
            "刚刚"
        }
    }

    private fun parseToLocalDateTime(input: String): java.time.LocalDateTime? {
        if (input.isBlank()) return null
        val trimmed = input.trim()

        // Try ISO instant with zone (e.g., 2026-01-13T20:02:01.123Z)
        try {
            val odt = java.time.OffsetDateTime.parse(trimmed)
            return odt.toLocalDateTime()
        } catch (_: Exception) {}

        // Try several common patterns
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss.SSS",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (p in patterns) {
            try {
                val fmt = java.time.format.DateTimeFormatter.ofPattern(p)
                return java.time.LocalDateTime.parse(trimmed, fmt)
            } catch (_: Exception) {}
        }

        // As a last resort, try replacing space with 'T' and parse ISO
        try {
            return java.time.LocalDateTime.parse(trimmed.replace(' ', 'T'))
        } catch (_: Exception) {}

        return null
    }

    /**
     * 回退到模拟数据（当API调用失败时）
     */
    private fun loadMockMessageData() {
        android.util.Log.d(TAG, "Falling back to mock data for messages page")

        // 只显示已关注用户的消息会话（关注后才在消息列表出现）
        val allThreads = MockDataGenerator.generateMessageThreads()
        val followedThreads = allThreads.filter { it.user.isFollowed }
        messageThreadAdapter = MessageThreadAdapter(followedThreads)
        messagesRecyclerView.layoutManager = LinearLayoutManager(this)
        if (messagesRecyclerView.itemDecorationCount == 0) {
            messagesRecyclerView.addItemDecoration(SpacingItemDecoration(dpToPx(0)))
        }
        messagesRecyclerView.adapter = messageThreadAdapter

        // 渲染顶部关注用户故事（圆形头像 + 名称），样式尽量与设计图一致
        messageStoriesContainer.removeAllViews()
        val friendStories = MockDataGenerator.generateFriendStories()
        friendStories.forEach { story ->
            val container = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.marginEnd = dpToPx(20)
                layoutParams = lp
            }

            val avatar = CircleImageView(this).apply {
                val size = dpToPx(48)
                layoutParams = LinearLayout.LayoutParams(size, size)
                // 加载头像（如果为空会显示占位）
                ImageLoader.loadCircleImageOptimized(this@MainActivity, story.user.avatar ?: "", this)
            }

            val label = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                text = story.user.nickname
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.white))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dpToPx(6), 0, 0)
                maxWidth = dpToPx(60)
                ellipsize = android.text.TextUtils.TruncateAt.END
                maxLines = 1
            }

            container.addView(avatar)
            container.addView(label)
            messageStoriesContainer.addView(container)
        }
    }

    /**
     * 获取认证Token
     */
    private fun getAuthToken(): String {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            prefs.getString("user_token", "") ?: ""
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Error getting auth token", e)
            ""
        }
    }

    /**
     * 显示消息页面的空状态
     */
    private fun showEmptyMessageState() {
        android.util.Log.d(TAG, "Showing empty message state")

        // 清空好友头像区域
        messageStoriesContainer.removeAllViews()

        // 创建空状态消息线程
        val emptyMessageThread = MessageThread(
            threadId = -1L,
            user = User(
                userId = -1L,
                username = "",
                nickname = "",
                avatar = "",
                gender = 0,
                birthday = "",
                signature = "",
                followCount = 0L,
                followerCount = 0L,
                videoCount = 0L,
                likeCount = 0L,
                isFollowed = false,
                createdAt = "",
                updatedAt = ""
            ),
            lastMessage = "还没有聊天记录，关注用户后开始聊天吧！",
            timestamp = "",
            unreadCount = 0,
            isMuted = false,
            tag = null,
            chatStatus = "EMPTY"
        )

        // 设置适配器显示空状态
        messageThreadAdapter = MessageThreadAdapter(listOf(emptyMessageThread))
        messagesRecyclerView.layoutManager = LinearLayoutManager(this)
        if (messagesRecyclerView.itemDecorationCount == 0) {
            messagesRecyclerView.addItemDecoration(SpacingItemDecoration(dpToPx(0)))
        }
        messagesRecyclerView.adapter = messageThreadAdapter
    }

    /**
     * 获取当前用户ID
     */
    private fun getCurrentUserId(): Long? {
        return try {
            val token = getAuthToken()
            android.util.Log.d(TAG, "Auth token present: ${token.isNotEmpty()}, length: ${token.length}")

            if (token.isNotEmpty()) {
                val userId = JwtUtils.getUserIdFromToken(token)
                android.util.Log.d(TAG, "Parsed user ID from token: $userId")
                userId.takeIf { it > 0 }
            } else {
                android.util.Log.w(TAG, "No auth token found")
                null
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to get current user ID", e)
            null
        }
    }

    /**
     * 在后端不可用或返回错误时，仍然显示持久化的顶部状态按钮和互动消息卡片
     */
    private fun showPersistentMessageUI(currentUserId: Long?) {
        try {
            // 构造一个空的 MessagePageResponse 用于渲染 UI（没有具体用户数据）
            val emptyRelated = mapOf<String, List<Long>>(
                "following" to emptyList(),
                "followers" to emptyList(),
                "mutual" to emptyList()
            )

            val emptyResponse = com.tiktok.android_app.model.MessagePageResponse(
                userId = currentUserId ?: 0L,
                relatedUsers = emptyRelated,
                conversations = emptyList(),
                chattingUserIds = emptyList(),
                filteredRelatedUserIds = emptyList(),
                chatStatuses = emptyList(),
                userInfos = emptyMap()
            )

            // 强制渲染顶部状态按钮（始终显示）和互动消息卡片（列表顶部）
            updateMessageStories(emptyResponse)
            updateMessageThreads(emptyResponse)
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to show persistent message UI", e)
            // 作为最后的保障，回退到空状态信息
            showEmptyMessageState()
        }
    }

    private fun createChipView(text: String): TextView {
        val chip = TextView(this)
        chip.text = text
        chip.setPadding(dpToPx(12), dpToPx(6), dpToPx(12), dpToPx(6))
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        chip.setTextColor(ContextCompat.getColor(this, R.color.tiktok_chip_text))
        chip.background = ContextCompat.getDrawable(this, R.drawable.bg_chip_dark)
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.marginEnd = dpToPx(8)
        chip.layoutParams = params
        return chip
    }

    private fun setupProfilePage() {
        // 尝试从API获取真实的用户信息
        loadUserProfileFromApi()
    }

    private fun loadUserProfileFromApi() {
        // 检查是否有有效的token
        val token = getStoredToken()
        if (token.isNullOrEmpty()) {
            // 没有token，显示错误信息
            android.util.Log.w("MainActivity", "No token found, showing login prompt")
            setupProfileWithError("请先登录")
            return
        }

        android.util.Log.d("MainActivity", "Token found, calling user profile API")

        // 调用API获取用户信息
        lifecycleScope.launch {
            try {
                android.util.Log.d("MainActivity", "Making API call to getUserProfile")
                val response = userApiService.getUserProfile()
                android.util.Log.d("MainActivity", "API response received: ${response.code()} ${response.message()}")

                if (response.isSuccessful && response.body()?.data != null) {
                    val userProfile = response.body()!!.data!!
                    android.util.Log.d("MainActivity", "Profile loaded successfully: ${userProfile.username} (${userProfile.nickname})")
                    setupProfileWithApiData(userProfile)
                } else {
                    // API调用失败，显示错误信息
                    val errorMessage = response.body()?.message ?: "获取用户信息失败 (${response.code()})"
                    android.util.Log.w("MainActivity", "API call failed: $errorMessage")
                    setupProfileWithError(errorMessage)
                }
            } catch (e: Exception) {
                // 网络错误或其他异常，显示错误信息
                android.util.Log.e("MainActivity", "Exception during API call", e)
                setupProfileWithError("网络连接失败，请检查网络后重试")
            }
        }
    }

    private fun setupProfileWithApiData(userProfile: UserProfileResponse) {
        android.util.Log.d("MainActivity", "设置API数据 - nickname: '${userProfile.nickname}', username: '${userProfile.username}'")
        ImageLoader.loadCircleImageOptimized(this, userProfile.avatar ?: "", profileAvatarView)

        // 加载封面背景
        // 优先使用本地缓存避免每次都网络拉取；只有当 backgroundCover URL 发生变化时才重新加载并更新缓存
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val storedCover = prefs.getString(PREF_KEY_BACKGROUND_COVER, null)
        val coverUrl = userProfile.backgroundCover ?: ""
        if (coverUrl.isBlank()) {
                            // 数据库为空，显示默认封面
                            ivMainCover.setImageResource(com.tiktok.android_app.R.drawable.background)
                            // 如果之前有缓存的URL，清空缓存
                            if (!storedCover.isNullOrBlank()) {
                                ImageLoader.invalidateImageCache(this)
                                prefs.edit().remove(PREF_KEY_BACKGROUND_COVER).apply()
                            }
        } else if (coverUrl == storedCover) {
            // URL 未变化，优先只从缓存加载，缓存未命中再回退到网络加载
            ImageLoader.loadImageFromCacheFirst(this, coverUrl, ivMainCover)
                        } else {
                            // URL 变化，清除旧缓存，网络加载最新封面并更新本地记录
                            ImageLoader.invalidateImageCache(this)
                            ImageLoader.loadImageFitCenter(this, coverUrl, ivMainCover)
                            prefs.edit().putString(PREF_KEY_BACKGROUND_COVER, coverUrl).apply()
                        }
        // 大标题显示 nickname（显示 nickname）
        profileDisplayName.text = userProfile.nickname ?: ""
        android.util.Log.d("MainActivity", "设置profileDisplayName为: '${profileDisplayName.text}'")
        // 次行显示 username（作为账号）
        profileDouyinId.text = userProfile.username

        // 使用真实API数据
        profileBio.text = userProfile.signature ?: "点击添加介绍，让大家认识你..."
        profileFavoriteCount.text = formatCount(userProfile.likeCount)
        profileMutualFollowCount.text = formatCount(userProfile.mutualFollowCount)
        profileFollowerCount.text = formatCount(userProfile.followerCount)
        profileFollowingCount.text = formatCount(userProfile.followCount)

        // 根据是否有简介显示不同内容和图标
        if (userProfile.signature.isNullOrBlank()) {
            android.util.Log.d("MainActivity", "显示默认简介文本和图标 - signature: '${userProfile.signature}'")
            profileSignature.text = "点击添加介绍，让大家认识你..."
            profileSignatureIcon.visibility = View.VISIBLE
        } else {
            android.util.Log.d("MainActivity", "显示用户简介内容，隐藏图标 - signature: '${userProfile.signature}'")
            profileSignature.text = userProfile.signature
            profileSignatureIcon.visibility = View.GONE
        }

        // 暂时使用模拟数据作为话题标签
        val mockProfile = MockDataGenerator.getProfileSummary()
        profileTopicTag.text = "#${mockProfile.topic}"

        // 私密作品项点击示例
        setupProfileClickListeners()

        // 点击昵称或简介或编辑主页进入编辑页面
        val openEditor = {
            val intent = android.content.Intent(this, EditProfileActivity::class.java).apply {
                putExtra("username", userProfile.username)
                putExtra("nickname", userProfile.nickname)
                putExtra("signature", userProfile.signature)
                putExtra("avatar", userProfile.avatar ?: "")
                putExtra("account", userProfile.username)
            }
            startActivityForResult(intent, REQUEST_CODE_EDIT_PROFILE)
        }

        profileDisplayName.setOnClickListener { openEditor() }
        profileSignature.setOnClickListener { openEditor() }
        btnEditProfile.setOnClickListener { openEditor() }
        // 点击头像也进入编辑资料页面，方便更换头像
        profileAvatarView.setOnClickListener { openEditor() }
    }

    private fun setupProfileWithError(errorMessage: String) {
        // 显示默认头像
        ImageLoader.loadCircleImageOptimized(this, "", profileAvatarView)

        // 显示错误信息
        profileDisplayName.text = "加载失败"
        profileDouyinId.text = errorMessage

        // 隐藏其他信息或显示为空
        profileBio.text = ""
        profileFavoriteCount.text = "0"
        profileMutualFollowCount.text = "0"
        profileFollowerCount.text = "0"
        profileFollowingCount.text = "0"
        profileSignature.text = ""
        profileTopicTag.text = ""

        // 设置退出登录按钮的点击监听器（即使在错误状态下也要能退出登录）
        setupProfileClickListeners()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        try {
        if (requestCode == REQUEST_CODE_EDIT_PROFILE && resultCode == RESULT_OK) {
            // 编辑资料页中有变更，重新从 API 拉取最新用户信息并刷新页面
            android.util.Log.d("MainActivity", "编辑资料页面返回，重新加载用户信息")
            loadUserProfileFromApi()
            try {
                if (data != null && data.getBooleanExtra("avatar_updated", false)) {
                    val message = data.getStringExtra("avatar_message") ?: "设置成功"
                    showSuccessPill(message)
                }
                // 如果封面被清空或更新，立即刷新主页头图以避免缓存旧图
                if (data != null && data.getBooleanExtra("cover_cleared", false)) {
                    ivMainCover.setImageResource(com.tiktok.android_app.R.drawable.background)
                    ImageLoader.invalidateImageCache(this)
                    val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    prefs.edit().remove(PREF_KEY_BACKGROUND_COVER).apply()
                } else if (data != null && data.getBooleanExtra("cover_updated", false)) {
                    // 强制刷新缓存并延迟由 loadUserProfileFromApi 更新最新图
                    ImageLoader.invalidateImageCache(this)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to show success message from EditProfileActivity", e)
            }
        }
        
        // 处理视频播放页面返回结果（删除视频等）
        if (requestCode == REQUEST_CODE_VIDEO_PLAY) {
            if (resultCode == VideoPlayActivity.RESULT_VIDEO_DELETED) {
                // 视频被删除，刷新当前tab
                refreshCurrentProfileTab()
            }
            
            // 处理视频更新（重新提交审核等）
            if (resultCode == VideoPlayActivity.RESULT_VIDEO_UPDATED) {
                Log.d(TAG, "视频状态已更新，刷新当前tab")
                refreshCurrentProfileTab()
            }
        }
        
        // 处理视频发布成功
        if (requestCode == REQUEST_CODE_VIDEO_UPLOAD && resultCode == RESULT_OK && data?.getBooleanExtra("publish_success", false) == true) {
            Log.d(TAG, "视频发布成功，刷新当前tab")
            refreshCurrentProfileTab()
        }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to handle onActivityResult", e)
        }
    }
    
    /**
     * 刷新当前选中的个人资料页Tab
     */
    private fun refreshCurrentProfileTab() {
        when (currentProfileTab) {
            ProfileTab.WORKS -> loadMyVideos(refresh = true)
            ProfileTab.RECOMMEND -> loadRecommendVideos(refresh = true)
            ProfileTab.COLLECTION -> loadCollectionVideos(refresh = true)
            ProfileTab.LIKES -> loadLikedVideos(refresh = true)
        }
    }
    
    /**
     * 显示发布成功提示 - 灰色透明居中提示
     */
    private fun showPublishSuccessTip() {
        try {
            val rootView = findViewById<android.widget.FrameLayout>(android.R.id.content)
            val textView = android.widget.TextView(this).apply {
                text = "发布成功，等待审核"
                setTextColor(android.graphics.Color.WHITE)
                textSize = 14f
                setPadding(dpToPx(16), dpToPx(10), dpToPx(16), dpToPx(10))
                // 背景为灰色半透明圆角
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = dpToPx(24f)
                    setColor(android.graphics.Color.parseColor("#99000000"))  // 灰色半透明背景
                }
                alpha = 0f
            }

            val params = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.CENTER
            }

            rootView.addView(textView, params)

            // 出现动画 -> 保持 -> 消失
            textView.translationY = -dpToPx(6f)
            textView.animate().alpha(1f).translationYBy(dpToPx(6f)).setDuration(200).withEndAction {
                textView.postDelayed({
                    textView.animate().alpha(0f).setDuration(200).withEndAction {
                        try { rootView.removeView(textView) } catch (_: Exception) {}
                    }.start()
                }, 2000)
            }.start()
        } catch (e: Exception) {
            Log.e(TAG, "showPublishSuccessTip failed", e)
        }
    }

    private fun setupLogoutButtonClickListener() {
        // 退出登录按钮（侧滑菜单）
        try {
            val btnLogout = findViewById<LinearLayout?>(R.id.btnLogout)
            btnLogout?.setOnClickListener {
                try {
                    val dialogView = layoutInflater.inflate(R.layout.dialog_confirm_logout, null)
                    val tvSubtitle = dialogView.findViewById<android.widget.TextView>(R.id.tvLogoutSubtitle)
                    // show current profile display name with @
                    val displayName = try { profileDisplayName.text.toString() } catch (_: Exception) { "该用户" }
                    tvSubtitle.text = "@$displayName"

                    val alertDialog = AlertDialog.Builder(this).create()
                    alertDialog.setView(dialogView)
                    alertDialog.show()
                    // make dialog window background transparent so our rounded drawable shows correctly
                    alertDialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
                    // enforce dialog width in pixels (dp -> px)
                    try {
                        val widthPx = dpToPx(260)
                        alertDialog.window?.setLayout(widthPx, WindowManager.LayoutParams.WRAP_CONTENT)
                    } catch (_: Exception) {}

                    val btnCancel = dialogView.findViewById<android.widget.TextView>(R.id.btnCancelLogout)
                    val btnConfirm = dialogView.findViewById<android.widget.TextView>(R.id.btnConfirmLogout)

                    btnCancel.setOnClickListener {
                        alertDialog.dismiss()
                    }

                    btnConfirm.setOnClickListener {
                        try {
                            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                            prefs.edit()
                                .remove("user_token")
                                .remove("user_id")
                                .apply()
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to clear prefs on logout", e)
                        }

                        // 同时清除 user_prefs 中的用户信息
                        try {
                            val userPrefs = getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
                            userPrefs.edit().clear().apply()
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to clear user_prefs on logout", e)
                        }

                        alertDialog.dismiss()
                        closeProfileSideMenuPanel()
                        try {
                            switchToTab(MainTab.HOME)
                            bottomNavigationView.selectedItemId = R.id.nav_home
                            // 显示退出登录成功的提示
                            showSuccessPill("退出登录成功")
                        } catch (e: Exception) {}
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to show logout dialog", e)
                }
            }
        } catch (_: Exception) {}
    }

    private fun setupProfileWithMockData() {
        val profile = MockDataGenerator.getProfileSummary()
        ImageLoader.loadCircleImageOptimized(this, profile.user.avatar ?: "", profileAvatarView)
        // mock 数据：大标题仅显示 nickname，次行显示 username
        profileDisplayName.text = profile.user.nickname ?: ""
        profileDouyinId.text = profile.user.username
        profileBio.text = profile.bio
        profileFavoriteCount.text = formatCount(profile.favoriteCount)
        profileMutualFollowCount.text = formatCount(profile.mutualFollowCount)
        profileFollowerCount.text = formatCount(profile.followerCount)
        profileFollowingCount.text = formatCount(profile.followingCount)

        // 根据是否有简介显示不同内容和图标
        if (profile.user.signature.isNullOrBlank()) {
            android.util.Log.d("MainActivity", "Mock数据：显示默认简介文本和图标 - signature: '${profile.user.signature}'")
            profileSignature.text = "点击添加介绍，让大家认识你..."
            profileSignatureIcon.visibility = View.VISIBLE
        } else {
            android.util.Log.d("MainActivity", "Mock数据：显示用户简介内容，隐藏图标 - signature: '${profile.user.signature}'")
            profileSignature.text = profile.user.signature
            profileSignatureIcon.visibility = View.GONE
        }

        profileTopicTag.text = "#${profile.topic}"

        // 私密作品项点击示例
        setupProfileClickListeners()
    }

    private fun setupProfileClickListeners() {
        // 私密作品和年度回忆功能已移至视频网格显示，此处保留空实现以防其他地方调用

        // 设置退出登录按钮的点击监听器
        setupLogoutButtonClickListener()
    }

    /**
     * 关闭侧滑菜单（可从任意地方调用）
     */
    private fun closeProfileSideMenuPanel() {
        try {
            val profileSideMenuContainer = findViewById<android.widget.FrameLayout?>(R.id.profileSideMenuContainer)
            val profileSideMenuPanel = findViewById<android.view.View?>(R.id.profileSideMenuPanel)
            val profileSideMenuScrim = findViewById<android.view.View?>(R.id.profileSideMenuScrim)

            profileSideMenuScrim?.animate()?.alpha(0f)?.setDuration(180)?.start()
            try {
                val bottomNav = findViewById<android.view.View>(R.id.bottomNavigationView)
                val pageContainer = findViewById<android.view.View>(R.id.pageContainer)
                bottomNav?.animate()?.translationX(0f)?.setDuration(220)?.start()
                pageContainer?.animate()?.translationX(0f)?.setDuration(220)?.start()
            } catch (_: Exception) {}
            val targetX = profileSideMenuPanel?.width?.toFloat() ?: (300 * resources.displayMetrics.density)
            profileSideMenuPanel?.animate()?.translationX(targetX)?.setDuration(220)?.withEndAction {
                profileSideMenuContainer?.visibility = android.view.View.GONE
            }?.start()
        } catch (e: Exception) {
            Log.e(TAG, "closeProfileSideMenuPanel failed", e)
        }
    }
    
    /**
     * 获取当前播放的视频视图
     */
    private fun getCurrentVideoView(): com.tiktok.android_app.widget.ExoVideoView? {
        return try {
            if (!::viewPagerRecyclerView.isInitialized) return null
            val recyclerView = videoViewPager.getChildAt(0) as RecyclerView
            val viewHolder = recyclerView.findViewHolderForAdapterPosition(currentPosition)
            viewHolder?.itemView?.findViewById(R.id.videoPlayerView)
        } catch (e: Exception) {
            Log.e(TAG, "获取当前视频视图失败", e)
            null
        }
    }

    /**
     * 刷新当前视频ViewHolder，确保视频播放器重新初始化
     * 用于从其他页面回到首页时，重新初始化跳过的播放器
     */
    private fun refreshCurrentVideoViewHolder() {
        try {
            if (!::viewPagerRecyclerView.isInitialized) return

            val recyclerView = videoViewPager.getChildAt(0) as RecyclerView
            val viewHolder = recyclerView.findViewHolderForAdapterPosition(currentPosition) as? TiktokAdapter.TiktokViewHolder

            viewHolder?.let { holder ->
                val video = tiktokAdapter.getVideos()[currentPosition]
                Log.d(TAG, "刷新当前视频ViewHolder: position=$currentPosition, videoId=${video.videoId}")

                // 强制重新设置视频数据，这样会触发播放器初始化
                holder.videoView.setVideoData(video)
            }
        } catch (e: Exception) {
            Log.e(TAG, "刷新当前视频ViewHolder失败", e)
        }
    }

    /**
     * 深度清理所有视频播放器和相关资源
     * 用于切换到非首页时，彻底清理播放器相关资源
     */
    private fun deepCleanupVideoPlayers() {
        try {
            if (!::viewPagerRecyclerView.isInitialized) return

            Log.d(TAG, "开始深度清理视频播放器")
            val recyclerView = videoViewPager.getChildAt(0) as RecyclerView
            val childCount = recyclerView.childCount

            for (i in 0 until childCount) {
                val itemView = recyclerView.getChildAt(i)
                val viewHolder = itemView.tag as? TiktokAdapter.TiktokViewHolder

                viewHolder?.let { holder ->
                    Log.d(TAG, "清理ViewHolder position=${holder.currentPosition}的播放器")
                    try {
                        // 强制清理播放器和所有相关资源
                        holder.videoView.forceCleanup()
                    } catch (e: Exception) {
                        Log.w(TAG, "清理播放器时出现异常，跳过: ${e.message}")
                        // 忽略清理异常，继续下一个
                    }
                }
            }

            Log.d(TAG, "深度清理视频播放器完成")
        } catch (e: Exception) {
            Log.e(TAG, "深度清理视频播放器失败", e)
        }
    }

    private fun getCurrentViewHolder(): TiktokAdapter.TiktokViewHolder? {
        return try {
            if (!::viewPagerRecyclerView.isInitialized) return null
            viewPagerRecyclerView.findViewHolderForAdapterPosition(currentPosition) as? TiktokAdapter.TiktokViewHolder
        } catch (e: Exception) {
            Log.e(TAG, "获取当前ViewHolder失败", e)
            null
        }
    }
    
    /**
     * 更新进度条
     */
    private fun updateProgressBar(currentPosition: Long, duration: Long, progress: Int, showTime: Boolean = false) {
        videoProgressBar.progress = progress
        if (showTime) {
            updateVideoTimeDisplay(currentPosition, duration)
        }
    }

    /**
     * 更新视频时间显示
     */
    private fun updateVideoTimeDisplay(currentPosition: Long, duration: Long) {
        // 规范化并防护异常的duration值（某些设备/来源可能返回非毫秒单位或异常值）
        val normDuration = normalizeDurationMs(duration)
        val normCurrent = when {
            normDuration <= 0L -> 0L
            currentPosition < 0L -> 0L
            currentPosition > normDuration -> normDuration
            else -> currentPosition
        }

        val currentTime = formatTime(normCurrent)
        val totalTime = formatTime(normDuration)
        videoTimeDisplay.text = "$currentTime / $totalTime"
    }

    /**
     * 格式化时间为MM:SS格式
     */
    private fun formatTime(milliseconds: Long): String {
        val seconds = (milliseconds / 1000).toInt()
        val minutes = seconds / 60
        val remainingSeconds = seconds % 60
        return String.format("%02d:%02d", minutes, remainingSeconds)
    }

    /**
     * 规范化 duration（有些平台可能返回微秒或异常极大值）
     */
    private fun normalizeDurationMs(duration: Long): Long {
        if (duration <= 0L) return 0L
        // 如果返回值极大（> ~11天），很可能是微秒或其他单位，尝试除以1000
        if (duration > 1_000_000_000L) {
            return duration / 1000L
        }
        return duration
    }

    private fun switchToTab(tab: MainTab) {
        if (currentTab == tab) return
        currentTab = tab
        val mallContainerView = findViewById<View>(R.id.mallContainer)
        val topNavigationBar = findViewById<View>(R.id.topNavigationBar)

        homeContainer.visibility = if (tab == MainTab.HOME) View.VISIBLE else View.GONE
        messagesContainer.visibility = if (tab == MainTab.MESSAGES) View.VISIBLE else View.GONE
        profileContainer.visibility = if (tab == MainTab.PROFILE) View.VISIBLE else View.GONE
        mallContainerView.visibility = if (tab == MainTab.MALL) View.VISIBLE else View.GONE

        // 根据页面设置状态栏显示/隐藏
        if (tab == MainTab.HOME) {
            // 首页：隐藏状态栏，全屏播放视频
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        } else {
            // 其他页面：显示状态栏
            @Suppress("DEPRECATION")
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            // 为非首页页面设置合适的状态栏样式
            if (tab == MainTab.MALL) {
                applyMallLightTheme()
            } else {
                // 消息页和个人页面的状态栏样式
                setStatusBarAppearance(lightBackground = false, color = ContextCompat.getColor(this, R.color.transparent))
            }
        }

        // 切换到消息页面时，加载最新的消息数据
        if (tab == MainTab.MESSAGES) {
            android.util.Log.d(TAG, "Switching to messages tab, loading latest data")
            loadMessagePageData()
        }

        // 控制顶部导航栏的显示/隐藏
        // 在消息页和我的页面隐藏顶部导航栏
        topNavigationBar.visibility = when (tab) {
            MainTab.MESSAGES, MainTab.PROFILE -> View.GONE
            else -> View.VISIBLE
        }

        // 切换页面时重置2倍速状态和隐藏覆盖层
        if (tab != MainTab.HOME) {
            cancelDoubleSpeed()
        }

        // 控制视频缓冲下载
        if (tab == MainTab.HOME) {
            // 回到首页：恢复视频缓冲下载
            videoCachePreloadManager.restartAllPreloadTasks()
            videoCacheManager.restartDownloads()

            // 更新页面状态
            isOnHomePage = true

            videoProgressBar.visibility = View.VISIBLE
            videoTimeDisplay.visibility = View.GONE  // 默认隐藏，只有拖动进度条时才显示

            // 强制刷新当前页面的ViewHolder，确保视频播放器重新初始化
            refreshCurrentVideoViewHolder()

            startPlay(currentPosition)
            // 恢复默认深色主题（用于视频播放页）
            applyDefaultDarkTheme()
        } else {
            // 切换到其他页面：停止视频缓冲下载
            videoCachePreloadManager.stopAllPreloadTasks()
            videoCacheManager.stopAllDownloads()

            // 更新页面状态 - 不在首页，不初始化视频播放器
            isOnHomePage = false

            if (tab == MainTab.MALL) {
            // 切换到商城时应用亮色主题
            applyMallLightTheme()
        } else {
            // 消息页和个人资料页也使用深色主题（透明状态栏）
            applyDefaultDarkTheme()
            }
            videoProgressBar.visibility = View.GONE
            videoTimeDisplay.visibility = View.GONE

            // 只暂停视频并保存进度，不清理播放器
            // 这样返回首页时可以继续播放，避免播放器内部线程死亡的问题
            pauseAllVideos()
        }
    }

    private fun formatCount(value: Long): String {
        return when {
            value > 999900000000L -> "9999亿+" // 超过9999亿
            value >= 100000000L -> { // 1亿及以上
                val billion = value / 100000000L
                "${billion}亿"
            }
            value >= 10000L -> { // 1万及以上
                val wan = value / 10000L
                "${wan}万"
            }
            else -> value.toString() // 小于1万直接显示
        }
    }

    private fun dpToPx(dp: Int): Int {
        val density = resources.displayMetrics.density
        return (dp * density + 0.5f).toInt()
    }

    /**
     * 显示消息页面添加按钮的下拉菜单
     */
    private fun showAddMessagePopup(anchor: View) {
        android.util.Log.d("MainActivity", "showAddMessagePopup called")
        
        // 创建下拉菜单布局
        val popupView = layoutInflater.inflate(R.layout.popup_add_message, null)
        android.util.Log.d("MainActivity", "popupView inflated: $popupView")
        
        // 创建PopupWindow
        val popupWindow = PopupWindow(
            popupView,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            // 设置背景以确保点击外部可以关闭
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            elevation = 8f
            isOutsideTouchable = true
            isFocusable = true
            setTouchInterceptor(object : android.view.View.OnTouchListener {
                override fun onTouch(v: android.view.View?, event: MotionEvent): Boolean {
                    if (event.action == MotionEvent.ACTION_OUTSIDE) {
                        dismiss()
                        return true
                    }
                    return false
                }
            })
        }
        
        android.util.Log.d("MainActivity", "popupWindow created: $popupWindow")

        // 设置菜单项点击事件
        popupView.findViewById<LinearLayout>(R.id.menuMyQrCode)?.setOnClickListener {
            popupWindow.dismiss()
            showMyQrCodeDialog()
        }

        popupView.findViewById<LinearLayout>(R.id.menuAddFriend)?.setOnClickListener {
            popupWindow.dismiss()
            val intent = Intent(this, AddFriendActivity::class.java)
            startActivity(intent)
        }

        popupView.findViewById<LinearLayout>(R.id.menuScanQr)?.setOnClickListener {
            popupWindow.dismiss()
            val intent = Intent(this, ScanQrActivity::class.java)
            startActivity(intent)
        }

        // 计算显示位置 - 在按钮下方居中显示
        // 使用更简单的方式显示 PopupWindow
        popupWindow.showAsDropDown(anchor, 0, 8, android.view.Gravity.CENTER_HORIZONTAL)
        android.util.Log.d("MainActivity", "popupWindow showAsDropDown called")
    }

    /**
     * 显示我的二维码对话框
     */
    private fun showMyQrCodeDialog() {
        val dialog = AlertDialog.Builder(this).create()
        val dialogView = layoutInflater.inflate(R.layout.dialog_my_qrcode, null)
        
        val ivQrCode = dialogView.findViewById<ImageView>(R.id.ivQrCode)
        val tvNickname = dialogView.findViewById<TextView>(R.id.tvUserNickname)
        val tvUsername = dialogView.findViewById<TextView>(R.id.tvUserUsername)
        
        // 加载用户信息并生成二维码
        loadCurrentUserForQrCode(ivQrCode, tvNickname, tvUsername)
        
        dialog.setView(dialogView)
        dialog.show()
        
        // 设置对话框宽度
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.85).toInt(),
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    /**
     * 加载当前用户信息并生成二维码
     */
    private fun loadCurrentUserForQrCode(ivQrCode: ImageView, tvNickname: TextView, tvUsername: TextView) {
        if (!::userApiService.isInitialized) {
            userApiService = ApiClient.createService(UserApiService::class.java)
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = userApiService.getUserProfile()
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val userProfile = response.body()?.data
                        if (userProfile != null) {
                            tvNickname.text = userProfile.nickname ?: "未设置昵称"
                            tvUsername.text = "账号: ${userProfile.username}"
                            
                            // 生成二维码
                            try {
                                val qrContent = "app://user/${userProfile.userId}"
                                val qrBitmap = generateQrBitmap(qrContent, 180, true)
                                ivQrCode.setImageBitmap(qrBitmap)
                            } catch (e: Exception) {
                                Log.e("MainActivity", "generate qr failed", e)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("MainActivity", "load user profile failed", e)
            }
        }
    }

    /**
     * 根据文本生成圆形二维码 Bitmap
     */
    private fun generateQrBitmap(content: String, size: Int, forceVersion: Boolean = false): Bitmap {
        return try {
            val sizes = intArrayOf(size, size)
            val colors = intArrayOf(android.graphics.Color.BLACK, android.graphics.Color.WHITE)
            createQRCode(content, 0.0f, sizes, colors, 0, 2, 1, 0.8f, 0.95f, forceVersion)
        } catch (e: Exception) {
            generateQrBitmapFallback(content, size, forceVersion)
        }
    }

    private fun generateQrBitmapFallback(content: String, size: Int, forceVersion: Boolean = false): Bitmap {
        val hints = hashMapOf<EncodeHintType, Any>()
        hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
        if (forceVersion) {
            hints[EncodeHintType.QR_VERSION] = 4
        }
        val bitMatrix: BitMatrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val width = bitMatrix.width
        val height = bitMatrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (bitMatrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap
    }

    private fun createQRCode(content: String, psRandom: Float, sizes: IntArray, colors: IntArray, padding: Int, anchortype: Int, contenttype: Int, ratio: Float, contentratiod: Float, forceVersion: Boolean = false): Bitmap {
        val outputWidth = sizes[0]
        val outputHeight = sizes[1]
        val qrColor = colors[0]
        val bgColor = colors[1]

        val hints = hashMapOf<EncodeHintType, Any>()
        hints[EncodeHintType.CHARACTER_SET] = "utf-8"
        hints[EncodeHintType.MARGIN] = 0
        if (forceVersion) {
            hints[EncodeHintType.QR_VERSION] = 4
        }

        val qrCode = Encoder.encode(content, ErrorCorrectionLevel.H, hints)
        val matrix = qrCode.matrix
        val originalWidth = matrix.width
        val originalHeight = matrix.height

        var outputWidthAdjusted = Math.max(originalWidth, outputWidth)
        var outputHeightAdjusted = Math.max(originalHeight, outputHeight)

        val originalPadding = Math.min(outputWidthAdjusted / (originalWidth + 2), outputHeightAdjusted / (originalHeight + 2))
        val finalPadding = Math.max(padding, originalPadding)

        val cellWidth = Math.min((outputWidthAdjusted - finalPadding * 2) / originalWidth, (outputHeightAdjusted - finalPadding * 2) / originalHeight)

        val outputLeft = (outputWidthAdjusted - cellWidth * originalWidth) / 2
        val outputTop = (outputHeightAdjusted - cellWidth * originalHeight) / 2

        val cellMid = (cellWidth * 1.0f / 2)

        val paint = Paint()
        paint.color = qrColor
        paint.style = Paint.Style.FILL
        paint.isAntiAlias = true

        val bitmap = Bitmap.createBitmap(outputWidthAdjusted, outputHeightAdjusted, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(bgColor)
        val canvas = Canvas(bitmap)

        val ignoreMatrix = BitMatrix(originalWidth, originalHeight)

        if (anchortype == 2) {
            drawCircleAnchor(outputWidthAdjusted, outputHeightAdjusted, originalWidth, originalHeight, cellMid, cellWidth.toFloat(), paint, canvas, qrColor, ignoreMatrix, ratio)
        }

        val cellFour = cellWidth / 4

        for (y in 0 until originalHeight) {
            for (x in 0 until originalWidth) {
                if (matrix.get(x, y).toInt() == 1) {
                    if ((x < 7 && y < 7) || (x >= originalWidth - 7 && y < 7) || (x < 7 && y >= originalHeight - 7)) {
                        continue
                    }

                    if (contenttype == 1) {
                        val outputY = outputTop + y * cellWidth + cellMid
                        val outputX = outputLeft + x * cellWidth + cellMid
                        val radius = (cellWidth * contentratiod / 2).toFloat()
                        canvas.drawCircle(outputX, outputY, radius, paint)
                    } else {
                        val left = (outputLeft + x * cellWidth + cellFour).toFloat()
                        val top = (outputTop + y * cellWidth + cellFour).toFloat()
                        val rect = RectF(left, top, left + cellWidth - cellFour * 2, top + cellWidth - cellFour * 2)
                        canvas.drawRect(rect, paint)
                    }
                }
            }
        }

        return Bitmap.createScaledBitmap(bitmap, outputWidth, outputHeight, true)
    }

    private fun drawCircleAnchor(outputWidth: Int, outputHeight: Int, originalWidth: Int, originalHeight: Int, cellMid: Float, cellWidth: Float, paint: Paint, canvas: Canvas, qrColor: Int, ignoreMatrix: BitMatrix, ratio: Float) {
        val outputLeft = (outputWidth - cellWidth * originalWidth) / 2
        val outputTop = (outputHeight - cellWidth * originalHeight) / 2
        val anchorSize = (7 * cellWidth * ratio).toInt()
        val anchorRadius = anchorSize / 2f
        val bigCirclePaint = Paint()
        bigCirclePaint.color = qrColor
        bigCirclePaint.style = Paint.Style.STROKE
        bigCirclePaint.strokeWidth = cellWidth
        bigCirclePaint.isAntiAlias = true

        val positions = listOf(
            Pair(0, 0),
            Pair(originalWidth - 7, 0),
            Pair(0, originalHeight - 7)
        )

        for ((bx, by) in positions) {
            val centerX = outputLeft + bx * cellWidth + cellMid
            val centerY = outputTop + by * cellWidth + cellMid
            canvas.drawCircle(centerX, centerY, anchorRadius, bigCirclePaint)

            for (i in bx until bx + 7) {
                for (j in by until by + 7) {
                    if (i in 0 until originalWidth && j in 0 until originalHeight) {
                        ignoreMatrix.set(i, j)
                    }
                }
            }
        }
    }

    /**
     * 显示提示信息
     */
    private fun showToast(message: String) {
        UnifiedToast.showCenter(this, message, ColorTheme.DARK_TRANSPARENT)
    }

    /**
     * 打开观看历史页面
     */
    private fun openWatchHistory() {
        try {
            val intent = Intent(this, WatchHistoryActivity::class.java)
            startActivity(intent)
        } catch (e: Exception) {
            showToast("无法打开观看历史")
        }
    }

    /**
     * 打开常访的人页面
     */
    private fun openVisitedUsers() {
        try {
            val intent = Intent(this, VisitedUsersActivity::class.java)
            startActivity(intent)
        } catch (e: Exception) {
            showToast("无法打开常访的人")
        }
    }

    /**
     * 打开黑名单页面
     */
    private fun openBlacklist() {
        try {
            val intent = Intent(this, BlacklistActivity::class.java)
            startActivity(intent)
        } catch (e: Exception) {
            showToast("无法打开黑名单")
        }
    }
    
    /**
     * 在首页显示圆角提示气泡
     */
    private fun showSuccessPill(message: String) {
        try {
            Log.d(TAG, "showSuccessPill called with message: $message")
            val rootView = findViewById<FrameLayout>(android.R.id.content)
            val textView = TextView(this).apply {
                text = message
                setTextColor(android.graphics.Color.WHITE)
                textSize = 14f
                setPadding(dpToPx(16), dpToPx(8), dpToPx(16), dpToPx(8))
                // 背景为深色圆角
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = dpToPx(24f)
                    setColor(android.graphics.Color.parseColor("#2B2B2B"))
                }
                alpha = 0f
            }

            val params = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL
                topMargin = dpToPx(80)
            }

            rootView.addView(textView, params)

            // 出现动画 -> 保持 -> 消失
            textView.translationY = -dpToPx(6f)
            textView.animate().alpha(1f).translationYBy(dpToPx(6f)).setDuration(200).withEndAction {
                textView.postDelayed({
                    textView.animate().alpha(0f).setDuration(200).withEndAction {
                        try { rootView.removeView(textView) } catch (_: Exception) {}
                    }.start()
                }, 1600)
            }.start()
        } catch (e: Exception) {
            Log.e(TAG, "showSuccessPill failed", e)
        }
    }

    /**
     * 在首页显示登录成功的圆角提示气泡
     */
    private fun showLoginSuccessPill(displayName: String) {
        showSuccessPill("${displayName ?: "用户"}，欢迎回来！")
    }
    
    /**
     * 视频点击回调
     */
    private fun onVideoClick(video: Video) {
        // 在主界面直接处理视频交互，不需要跳转到其他页面
        // 这里可以添加双击点赞等手势处理
    }
    
    /**
     * 监控播放器池状态
     */
    private fun monitorPlayerPoolStatus() {
        if (!::viewPagerRecyclerView.isInitialized) return
        try {
            // 获取当前可见的视频视图
            val childCount = viewPagerRecyclerView.childCount
            for (i in 0 until childCount) {
                val itemView = viewPagerRecyclerView.getChildAt(i)
                val viewHolder = itemView.tag as? TiktokAdapter.TiktokViewHolder
                viewHolder?.videoView?.let { videoView ->
                    // 打印播放器池状态
                    videoView.logPlayerPoolStatus()
                    
                    // 如果发现多余播放器，进行清理
                    if (i == 0) { // 只对第一个可见视图执行清理
                        videoView.cleanupExcessPlayers()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "监控播放器池状态时出错: ${e.message}")
        }
    }
    
    /**
     * 强制清理所有多余播放器
     */
    private fun forceCleanupAllPlayers() {
        if (!::viewPagerRecyclerView.isInitialized) return
        try {
            Log.d("MainActivity", "开始强制清理所有多余播放器")
            
            val childCount = viewPagerRecyclerView.childCount
            for (i in 0 until childCount) {
                val itemView = viewPagerRecyclerView.getChildAt(i)
                val viewHolder = itemView.tag as? TiktokAdapter.TiktokViewHolder
                viewHolder?.videoView?.cleanupExcessPlayers()
            }
            
            Log.d("MainActivity", "强制清理所有多余播放器完成")
        } catch (e: Exception) {
            Log.e("MainActivity", "强制清理播放器时出错: ${e.message}")
        }
    }
    
    override fun onResume() {
        super.onResume()

        // 重置标志位，表示不再启动其他 Activity
        isStartingOtherActivity = false

        // 根据当前页面类型设置不同的状态栏样式
        when (currentTab) {
            MainTab.MALL -> {
                // 商城页面：应用亮色主题（白色状态栏）
                // 统一由 applyMallLightTheme 控制并保证白底深色图标
                applyMallLightTheme()
            }
            else -> {
                // 其他页面：应用深色主题（透明状态栏）
                applyDefaultDarkTheme()
            }
        }

        // 恢复时播放当前视频
        if (currentTab == MainTab.HOME && currentPosition >= 0) {
            // 更新页面状态
            isOnHomePage = true

            // 不再强制释放所有播放器，而是尝试复用现有的
            // 如果播放器内部线程已死亡，acquirePlayer 会自动创建新的

            // 添加短暂延迟，确保播放器完全初始化后再开始播放
            // 需要先检查 viewPagerRecyclerView 是否已初始化
            if (::viewPagerRecyclerView.isInitialized) {
                viewPagerRecyclerView.postDelayed({
                    startPlay(currentPosition)
                }, 100)
            }

            // 恢复视频缓冲下载
            videoCachePreloadManager.restartAllPreloadTasks()
            videoCacheManager.restartDownloads()
        }

        // 如果当前是消息页面，刷新消息数据以确保红点状态更新
        if (currentTab == MainTab.MESSAGES) {
            android.util.Log.d(TAG, "Resuming to messages tab, refreshing message data")
            loadMessagePageData()
        }

        // 监控播放器池状态
        monitorPlayerPoolStatus()
    }
    
    override fun onPause() {
        super.onPause()
        pauseAllVideos()
        // 注意：这里只暂停视频，不清理播放器
        // 这样返回首页时可以继续播放，避免播放器被强制释放
        // 播放器清理在 onStop 中真正离开应用时执行
    }
    
    override fun onStop() {
        super.onStop()
        pauseAllVideos()
        // 只有在 Activity 真正销毁（退出应用）时才清理播放器
        // 切换页面、进入其他 Activity 都不清理，这样可以返回继续播放
        if (isFinishing) {
            deepCleanupVideoPlayers()
        }
        // 确保在应用停止时停止所有缓冲下载
        videoCachePreloadManager.stopAllPreloadTasks()
        videoCacheManager.stopAllDownloads()
    }

    override fun onDestroy() {
        super.onDestroy()

        // 停止定时更新视频数据
        stopVideoStatsUpdate()

        // 断开应用级 WebSocket 连接（单例）
        com.tiktok.android_app.network.WebSocketProvider.disconnect()

        // 停止首页按钮动画
        stopHomeButtonPulseAnimation()

        // 强制清理所有多余播放器
        forceCleanupAllPlayers()

        // 释放视频播放器资源
        try {
            videoCachePreloadManager.release()
        } catch (e: Exception) {
            Log.e("MainActivity", "释放资源时出错: ${e.message}")
        }
    }

    /**
     * 初始化WebSocket连接
     */
    private fun initializeWebSocket(userId: Long) {
        // 使用单例 WebSocketProvider 管理连接，避免多实例导致重复广播
        val provider = com.tiktok.android_app.network.WebSocketProvider

        // 先设置所有回调
        provider.setOnMessageReceived { message ->
            runOnUiThread { handleIncomingMessage(message) }
        }
        provider.setOnConnectionStatusChanged { connected ->
            runOnUiThread { android.util.Log.d(TAG, "WebSocket connection status changed: $connected") }
        }
        provider.setOnError { error ->
            runOnUiThread { android.util.Log.e(TAG, "WebSocket error: $error") }
        }
        provider.setOnUserRelationChanged { affectedUserId, relationType ->
            runOnUiThread {
                android.util.Log.d(TAG, "User relation changed: user $affectedUserId, type: $relationType")
                handleUserRelationChanged(affectedUserId, relationType)
            }
        }
        provider.setOnNewChatAvailable { senderId, messageContent ->
            runOnUiThread {
                android.util.Log.d(TAG, "New chat available from user $senderId")
                handleNewChatAvailable(senderId, messageContent)
            }
        }
        provider.setOnChatRequestReceived { requesterId ->
            runOnUiThread {
                android.util.Log.d(TAG, "Chat request received from user $requesterId")
                handleChatRequestReceived(requesterId)
            }
        }
        provider.setOnMessagePageUpdate { updateType ->
            runOnUiThread {
                android.util.Log.d(TAG, "Message page update received: $updateType")
                handleMessagePageUpdate(updateType)
            }
        }

        // 注意：webSocketManager 是旧的实例，现在只保留 provider 的回调
        // 以下是遗留代码，暂时保留但不再使用
        webSocketManager?.onChatStatusUpdate = { otherUserId, newStatus, isOperator ->
            runOnUiThread {
                android.util.Log.d(TAG, "Chat status update received: otherUserId=$otherUserId, newStatus=$newStatus, isOperator=$isOperator")
                handleChatStatusUpdate(otherUserId, newStatus)
            }
        }

        webSocketManager?.onReadReceipt = { readerId, messageIds ->
            runOnUiThread {
                android.util.Log.d(TAG, "Read receipt received: reader $readerId read messages $messageIds")
                handleReadReceipt(readerId, messageIds)
            }
        }

        // 建立WebSocket连接（如果尚未连接）
        try {
            // 获取当前用户token
            val token = try {
                val prefs = getSharedPreferences("user_data", MODE_PRIVATE)
                val token = prefs.getString("token", "") ?: ""
                if (token.isNotEmpty()) token else null
            } catch (e: Exception) {
                null
            }
            
            // 如果未连接，则建立连接
            if (!provider.isConnected()) {
                android.util.Log.d(TAG, "WebSocket not connected, establishing connection for user $userId")
                provider.connect(userId, token)
            } else {
                android.util.Log.d(TAG, "WebSocket already connected for user $userId")
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to connect WebSocket: ${e.message}")
        }
        
        android.util.Log.d(TAG, "WebSocket initialized for user $userId")
    }

    /**
     * 处理已读回执
     */
    private fun handleReadReceipt(readerId: Long, messageIds: List<Long>) {
        android.util.Log.d(TAG, "Processing read receipt: reader $readerId read ${messageIds.size} messages")

        // 当收到已读回执时，刷新消息页面数据以获取准确的未读计数
        // 这样可以确保未读计数与服务器保持同步
        lifecycleScope.launch {
            try {
                android.util.Log.d(TAG, "Refreshing message page data after read receipt")
                loadMessagePageData()
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Failed to refresh message page data after read receipt", e)
            }
        }
    }

    /**
     * 处理接收到的消息（后台推送）
     */
    private fun handleIncomingMessage(message: com.tiktok.android_app.model.Message) {
        android.util.Log.d(TAG, "Received background message from ${message.senderId}: ${message.content}")
        android.util.Log.d(TAG, "Message details: id=${message.id}, senderId=${message.senderId}, receiverId=${message.receiverId}")

        val currentUserId = getCurrentUserId()
        
        // 判断是发送出去的消息还是接收到的消息
        val isOutgoingMessage = message.senderId == currentUserId
        val isIncomingMessage = message.receiverId == currentUserId

        // 如果当前在消息页面，刷新消息列表以显示新聊天
        if (currentTab == MainTab.MESSAGES) {
            android.util.Log.d(TAG, "On messages tab, refreshing message page data")
            loadMessagePageData()
        } else {
            // 不在消息页面时，更新底部导航栏的未读消息徽章
            // 注意：这里可能需要从服务器获取最新的未读数
            // 暂时使用本地缓存的数据更新徽章
            android.util.Log.d(TAG, "Not on messages tab, updating badge from cached threads")
            updateMessagesBadgeFromThreads()
        }
    }

    /**
     * 处理用户关系变化
     */
    private fun handleUserRelationChanged(affectedUserId: Long, relationType: String) {
        android.util.Log.d(TAG, "Handling user relation change: user $affectedUserId, type: $relationType")

        // 无论是否在消息页面，都刷新消息列表数据
        android.util.Log.d(TAG, "Refreshing message page data due to relation change")
        loadMessagePageData()
    }

    /**
     * 处理新聊天可用通知
     */
    private fun handleNewChatAvailable(senderId: Long, messageContent: String) {
        android.util.Log.d(TAG, "Handling new chat available from user $senderId, content: $messageContent")

        // 无论是否在消息页面，都刷新消息列表数据
        // 这是最可靠的确保新聊天出现在消息列表中的方式
        android.util.Log.d(TAG, "Refreshing message page data due to new chat available")
        loadMessagePageData()
    }

    /**
     * 处理聊天请求通知
     */
    private fun handleChatRequestReceived(requesterId: Long) {
        android.util.Log.d(TAG, "Handling chat request from user $requesterId")

        // 无论是否在消息页面，都刷新消息列表数据
        // 这是最可靠的确保消息列表同步的方式
        android.util.Log.d(TAG, "Refreshing message page data due to chat request")
        loadMessagePageData()
    }

    /**
     * 处理消息页面更新通知
     */
    private fun handleMessagePageUpdate(updateType: String) {
        android.util.Log.d(TAG, "=== HANDLE MESSAGE PAGE UPDATE ===")
        android.util.Log.d(TAG, "Handling message page update: $updateType")
        android.util.Log.d(TAG, "Current tab: $currentTab")

        // 无论是否在消息页面，都刷新消息列表数据
        // 这是最可靠的确保消息列表和红点同步的方式
        android.util.Log.d(TAG, "Refreshing message page data due to update notification")
        loadMessagePageData()
        
        android.util.Log.d(TAG, "=== END HANDLE MESSAGE PAGE UPDATE ===")
    }

    /**
     * 处理聊天状态更新通知
     */
    private fun handleChatStatusUpdate(otherUserId: Long, newStatus: String) {
        android.util.Log.d(TAG, "=== HANDLE CHAT STATUS UPDATE ===")
        android.util.Log.d(TAG, "Handling chat status update: otherUserId=$otherUserId, newStatus=$newStatus")
        android.util.Log.d(TAG, "Current tab: $currentTab")

        // 无论是否在消息页面，都刷新消息列表数据
        // 这是最可靠的确保消息列表和聊天状态同步的方式
        android.util.Log.d(TAG, "Refreshing message page data due to chat status update")
        loadMessagePageData()
        
        android.util.Log.d(TAG, "=== END HANDLE CHAT STATUS UPDATE ===")
    }

    
    /**
     * 显示评论底部弹窗
     */
    private fun showCommentBottomSheet(video: Video) {
        val bottomSheetFragment = BottomSheetCommentFragment.newInstance(video) { content ->
            // 处理新评论提交
            Log.d(TAG, "New comment: $content")
            // 这里可以调用API提交评论
        }
        bottomSheetFragment.setCommentSheetInteractionListener(object : BottomSheetCommentFragment.CommentSheetInteractionListener {
            override fun onSheetShown() {
                updateVideoPositionForComments(1f, animated = true)
            }

            override fun onSheetDismissed() {
                resetVideoPositionAfterComments()
            }

            override fun onSheetSlide(offset: Float) {
                updateVideoPositionForComments(offset)
            }

            override fun onCommentCountUpdated(videoId: Long, commentCount: Long) {
                tiktokAdapter?.updateCommentCount(videoId, commentCount)
            }
        })
        bottomSheetFragment.show(supportFragmentManager, "BottomSheetCommentFragment")
    }

    /**
     * 显示分享类型选择底部弹窗
     */
    private fun showShareBottomSheet(video: Video) {
        // 将Video转换为VideoItem
        val videoItem = com.tiktok.android_app.network.VideoItem(
            videoId = video.videoId,
            title = video.title,
            description = video.description,
            cover = video.cover,
            videoUrl = video.videoUrl,
            duration = video.duration,
            viewCount = video.viewCount,
            likeCount = video.likeCount
        )

        val bottomSheetFragment = ShareBottomSheetFragment.newInstance(videoItem)
        bottomSheetFragment.setOnShareToFriendListener { v: com.tiktok.android_app.network.VideoItem ->
            // 显示好友列表弹窗
            showShareFriendsBottomSheet(v)
        }
        bottomSheetFragment.setOnShareLinkListener { v: com.tiktok.android_app.network.VideoItem, newShareCount: Long ->
            // 生成分享链接成功，更新分享数
            Log.d(TAG, "Share link generated for video: ${v.videoId}, newShareCount: $newShareCount")
            updateCurrentVideoShareCount(newShareCount)
        }
        bottomSheetFragment.setOnSharePlatformListener { v: com.tiktok.android_app.network.VideoItem, newShareCount: Long ->
            // 分享到其他平台成功，更新分享数
            Log.d(TAG, "Share to platform for video: ${v.videoId}, newShareCount: $newShareCount")
            updateCurrentVideoShareCount(newShareCount)
        }
        bottomSheetFragment.show(supportFragmentManager, "ShareBottomSheetFragment")
    }

    /**
     * 显示好友列表弹窗（用于分享给好友）
     */
    private fun showShareFriendsBottomSheet(video: com.tiktok.android_app.network.VideoItem) {
        val bottomSheetFragment = ShareFriendsBottomSheetFragment.newInstance(video)
        bottomSheetFragment.setOnShareSuccessListener { friend, newShareCount ->
            // 分享成功，更新本地视频分享数
            Log.d(TAG, "Video shared to friend: ${friend.nickname}, newShareCount: $newShareCount")
            updateCurrentVideoShareCount(newShareCount)
        }
        bottomSheetFragment.show(supportFragmentManager)
    }

    /**
     * 显示举报对话框
     */
    private fun showReportDialog(video: Video) {
        // 检查登录状态
        val prefs = getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", 0)

        if (userId <= 0) {
            UnifiedToast.showCenter(this, "请先登录", ColorTheme.DARK_TRANSPARENT)
            val intent = Intent(this, LoginActivity::class.java)
            startActivity(intent)
            return
        }

        // 创建举报对话框
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_report, null)
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this, R.style.VideoEditDialog)
            .setView(dialogView)
            .create()

        // 获取控件
        val reasonRadioGroup = dialogView.findViewById<android.widget.RadioGroup>(R.id.reasonRadioGroup)
        val inputDescription = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.inputDescription)
        val descriptionCountText = dialogView.findViewById<TextView>(R.id.descriptionCountText)
        val btnCancel = dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnCancel)
        val btnSubmit = dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnSubmit)

        // 描述字数统计
        inputDescription?.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val length = s?.length ?: 0
                descriptionCountText?.text = "$length/200"
                descriptionCountText?.setTextColor(
                    if (length >= 180) ContextCompat.getColor(this@MainActivity, R.color.red)
                    else ContextCompat.getColor(this@MainActivity, R.color.gray)
                )
            }
        })

        // 取消按钮
        btnCancel?.setOnClickListener {
            dialog.dismiss()
        }

        // 提交按钮
        btnSubmit?.setOnClickListener {
            // 获取选中的举报原因
            val selectedReasonId = reasonRadioGroup?.checkedRadioButtonId
            val reason = when (selectedReasonId) {
                R.id.radioViolation -> ReportReason.VIOLATION_CONTENT
                R.id.radioInfringement -> ReportReason.INFRINGEMENT
                R.id.radioSpam -> ReportReason.SPAM
                R.id.radioInappropriate -> ReportReason.INAPPROPRIATE
                R.id.radioOther -> ReportReason.OTHER
                else -> {
                    UnifiedToast.showCenter(this, "请选择举报原因", ColorTheme.DARK_TRANSPARENT)
                    return@setOnClickListener
                }
            }

            // 获取详细描述
            val description = inputDescription?.text?.toString()?.takeIf { it.isNotBlank() }

            // 提交举报
            submitReport(userId, video.videoId, reason, description, dialog)
        }

        dialog.show()
    }

    /**
     * 提交举报到服务器
     */
    private fun submitReport(userId: Long, videoId: Long, reason: Int, description: String?, dialog: androidx.appcompat.app.AlertDialog) {
        lifecycleScope.launch {
            try {
                val request = com.tiktok.android_app.network.ReportRequest(
                    type = com.tiktok.android_app.network.ReportType.VIDEO,
                    targetId = videoId,
                    reason = reason,
                    description = description
                )

                val response = reportApiService.submitReport(request)

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val body = response.body()
                        if (body != null && body.code == 200) {
                            UnifiedToast.showCenter(this@MainActivity, "举报成功，我们会尽快处理", ColorTheme.DARK_TRANSPARENT)
                            dialog.dismiss()
                        } else {
                            // 服务器返回的错误信息
                            val errorMsg = body?.message ?: "举报失败"
                            if (errorMsg.contains("已经举报过")) {
                                UnifiedToast.showCenter(this@MainActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                            } else {
                                UnifiedToast.showCenter(this@MainActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                            }
                        }
                    } else {
                        Log.e(TAG, "Report failed: ${response.code()}")
                        UnifiedToast.showCenter(this@MainActivity, "举报失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error submitting report: ${e.message}")
                withContext(Dispatchers.Main) {
                    UnifiedToast.showCenter(this@MainActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 更新当前视频的分享数
     */
    private fun updateCurrentVideoShareCount(newShareCount: Long) {
        try {
            // 找到当前视频在列表中的位置
            val currentPosition = videoViewPager?.currentItem ?: return
            val videos = tiktokAdapter?.getVideos() ?: return
            if (currentPosition < 0 || currentPosition >= videos.size) return

            val currentVideo = videos[currentPosition]
            currentVideo.shareCount = newShareCount

            // 通知适配器更新
            tiktokAdapter?.notifyItemChanged(currentPosition, "share_update")

            Log.d(TAG, "Updated share count for video ${currentVideo.videoId}: $newShareCount")
        } catch (e: Exception) {
            Log.e(TAG, "Error updating share count", e)
        }
    }
    
    private fun updateVideoPositionForComments(offset: Float, animated: Boolean = false) {
        if (!::videoViewPager.isInitialized) return
        val normalizedOffset = offset.coerceIn(0f, 1f)
        if (videoViewPager.height == 0) {
            videoViewPager.post { updateVideoPositionForComments(normalizedOffset, animated) }
            return
        }

        if (animated) {
            animateCommentOffset(normalizedOffset)
        } else {
            setCommentOffset(normalizedOffset)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && currentTab == MainTab.MALL) {
            try {
                Log.d(TAG, "onWindowFocusChanged: reapplying mall theme on focus")
                applyMallLightTheme()
            } catch (_: Exception) {}
        }
    }

    private fun animateCommentOffset(targetOffset: Float) {
        commentOffsetAnimator?.cancel()
        val startOffset = currentCommentOffset
        if (startOffset == targetOffset) {
            applyCommentOffset(targetOffset)
            return
        }
        commentOffsetAnimator = ValueAnimator.ofFloat(startOffset, targetOffset).apply {
            duration = commentSheetShiftDuration
            interpolator = commentSheetShiftInterpolator
            addUpdateListener { animator ->
                val value = animator.animatedValue as Float
                applyCommentOffset(value)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    commentOffsetAnimator = null
                }

                override fun onAnimationCancel(animation: android.animation.Animator) {
                    commentOffsetAnimator = null
                }
            })
        }
        commentOffsetAnimator?.start()
    }

    private fun setCommentOffset(targetOffset: Float) {
        commentOffsetAnimator?.cancel()
        commentOffsetAnimator = null
        applyCommentOffset(targetOffset)
    }

    private fun applyCommentOffset(offset: Float) {
        val normalizedOffset = offset.coerceIn(0f, 1f)
        currentCommentOffset = normalizedOffset

        val targetScale = 1f - (1f - commentVideoMinScale) * normalizedOffset
        val translationY = -0.5f * videoViewPager.height * commentSheetHeightFraction * normalizedOffset

        videoViewPager.scaleX = targetScale
        videoViewPager.scaleY = targetScale
        videoViewPager.translationY = translationY

        updateInteractionChromeVisibility(normalizedOffset)
    }
    
    private fun resetVideoPositionAfterComments() {
        updateVideoPositionForComments(0f, animated = true)
    }

    private fun updateInteractionChromeVisibility(normalizedOffset: Float) {
        val holder = getCurrentViewHolder() ?: return
        val targetAlpha = (1f - normalizedOffset).coerceIn(0f, 1f)

        setChromeAlpha(holder.rightInteractionArea, targetAlpha)
        setChromeAlpha(holder.userInfoContainer, targetAlpha)
        setChromeAlpha(
            videoProgressBar,
            targetAlpha,
            skipIfGone = videoProgressBar.visibility == View.GONE
        )

        // 评论区展开时，强制隐藏视频时间显示
        if (normalizedOffset > 0f) {
            videoTimeDisplay.visibility = View.GONE
        } else {
            setChromeAlpha(
                videoTimeDisplay,
                targetAlpha,
                skipIfGone = videoTimeDisplay.visibility == View.GONE
            )
        }
    }

    private fun setChromeAlpha(
        view: View,
        targetAlpha: Float,
        skipIfGone: Boolean = false
    ) {
        if (skipIfGone && view.visibility == View.GONE && targetAlpha >= 1f) return

        val shouldBeVisible = targetAlpha > 0f
        view.alpha = targetAlpha
        view.visibility = if (shouldBeVisible) View.VISIBLE else View.INVISIBLE
    }
    
    private fun dpToPx(dp: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            resources.displayMetrics
        )
    }

    // For debounced seeking when user drags the SeekBar
    private val seekHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingSeekRunnable: Runnable? = null
    private var pendingSeekProgress: Int = -1
    // Remember last known duration (ms) to avoid showing 00:00 when player reports 0 briefly
    private var lastKnownDurationMs: Long = 0L

    /**
     * 获取状态栏高度
     */
    private fun getStatusBarHeight(): Int {
        val resourceId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resourceId > 0) {
            resources.getDimensionPixelSize(resourceId)
        } else {
            // 默认状态栏高度（如果获取失败）
            (24 * resources.displayMetrics.density).toInt()
        }
    }

    /**
     * 确保有有效的token（强制重新生成）
     */
    private fun ensureValidToken() {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

        // 检查是否已有有效的登录token（不以"eyJ"开头的测试token）
        val existingToken = prefs.getString("user_token", null)
        val hasValidLoginToken = existingToken != null &&
            existingToken.startsWith("eyJ") &&
            !existingToken.contains("test") // 排除测试token

        if (hasValidLoginToken) {
            // 已有有效的登录token，不需要覆盖
            android.util.Log.d("MainActivity", "Valid login token already exists, keeping it")
            return
        }

        // 没有有效的登录token，不自动生成测试token
        // 用户需要通过正常的登录流程获取token
        android.util.Log.d("MainActivity", "No valid login token found, user needs to login")
    }

    /**
     * 处理从分享消息进入视频的Intent
     * 支持通过videoId参数直接跳转到指定视频
     */
    private fun handleShareVideoIntent() {
        val videoId = intent.getLongExtra("videoId", 0)
        if (videoId > 0) {
            android.util.Log.d(TAG, "Handling share video intent, videoId: $videoId")
            // 跳转到指定视频
            navigateToVideo(videoId)
        }

        // 处理分享码
        val shareCode = intent.getStringExtra("shareCode")
        if (!shareCode.isNullOrBlank()) {
            android.util.Log.d(TAG, "Handling share code: $shareCode")
            fetchVideoByShareCode(shareCode)
        }
    }

    /**
     * 跳转到指定视频
     */
    private fun navigateToVideo(videoId: Long) {
        // 查找视频在列表中的位置
        val videos = tiktokAdapter.getVideos()
        val position = videos.indexOfFirst { it.videoId == videoId }
        if (position >= 0) {
            // 视频已在列表中，直接滑动到该位置
            videoViewPager.setCurrentItem(position, true)
        } else {
            // 视频不在列表中，需要先获取视频信息
            fetchVideoAndNavigate(videoId)
        }
    }

    /**
     * 获取视频信息并跳转到该视频
     */
    private fun fetchVideoAndNavigate(videoId: Long) {
        // 获取当前用户ID
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val token = prefs.getString("user_token", null)
        val userId = if (token != null) {
            try {
                JwtUtils.getUserIdFromToken(token)
            } catch (e: Exception) {
                0L
            }
        } else {
            0L
        }

        lifecycleScope.launch {
            try {
                val response = recommendApiService.getVideoDetail(videoId, userId)
                if (response.isSuccessful && response.body()?.data != null) {
                    val video = response.body()!!.data!!
                    // 将视频添加到列表最前面
                    tiktokAdapter.insertVideo(0, video)
                    // 跳转到该视频
                    videoViewPager.setCurrentItem(0, true)
                } else {
                    android.util.Log.w(TAG, "Failed to fetch video: ${response.code()}")
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Error fetching video", e)
            }
        }
    }

    /**
     * 通过分享码获取视频信息
     */
    private fun fetchVideoByShareCode(shareCode: String) {
        lifecycleScope.launch {
            try {
                val response = recommendApiService.getVideoByShareCode(shareCode)
                if (response.isSuccessful && response.body()?.data != null) {
                    val shareRecord = response.body()!!.data!!
                    // 跳转到视频
                    navigateToVideo(shareRecord.videoId)
                } else {
                    android.util.Log.w(TAG, "Failed to fetch video by share code: ${response.code()}")
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Error fetching video by share code", e)
            }
        }
    }

    /**
     * 获取存储的token
     */
    private fun getStoredToken(): String? {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", null)

            android.util.Log.d("MainActivity", "getStoredToken: ${if (token != null) "present (${token.length} chars)" else "null"}")
            android.util.Log.d("MainActivity", "Token value: ${token?.take(20) ?: "null"}...")
            token
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "Error getting stored token", e)
            null
        }
    }

    /**
     * 登录态检查（检查是否有有效的登录token，排除测试token）
     */
    private fun isUserLoggedIn(): Boolean {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", null)
            token != null &&
                token.startsWith("eyJ") &&
                !token.contains("test") // 排除测试token
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 统一设置状态栏外观（背景色 + 图标颜色）
     * @param lightBackground true 表示背景为浅色，图标使用深色；false 表示背景为深色或透明，图标使用浅色
     * @param color 状态栏背景色（默认使用当前 window.statusBarColor）
     */
    private fun setStatusBarAppearance(lightBackground: Boolean, color: Int? = null) {
        try {
            // 保证状态栏可见并允许绘制背景
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            color?.let { window.statusBarColor = it }

            // 使用 WindowInsetsControllerCompat 设置图标颜色（AndroidX 兼容方式）
            try {
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                Log.d(TAG, "setStatusBarAppearance called: lightBackground=$lightBackground, requestedColor=${color ?: window.statusBarColor}")
                controller.isAppearanceLightStatusBars = lightBackground
                // 确保系统栏可见（防止被隐藏或沉浸式模式影响）
                try {
                    controller.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                } catch (_: Exception) {
                    // ignore
                }
                Log.d(TAG, "setStatusBarAppearance applied: statusBarColor=${window.statusBarColor}, isAppearanceLightStatusBars=$lightBackground")
            } catch (e: Exception) {
                // 兼容老平台：使用 systemUiVisibility 回退
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = if (lightBackground) {
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                } else {
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                }
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "设置状态栏外观失败", e)
        }
    }

    /**
     * 调整商城容器以避开状态栏（添加/移除 padding 和定位规则）
     */
    private fun adjustMallContainerForStatusBar(enableTopArea: Boolean) {
        try {
            val mallContainer = findViewById<View>(R.id.mallContainer) ?: return
            // padding 顶部处理
            val statusBarHeight = if (enableTopArea) getStatusBarHeight() else 0
            mallContainer.setPadding(
                mallContainer.paddingLeft,
                statusBarHeight,
                mallContainer.paddingRight,
                mallContainer.paddingBottom
            )

            // 仅设置 padding，布局定位（BELOW topNavigationBar）由 XML 控制以保证 Activity 顶栏可见
        } catch (e: Exception) {
            android.util.Log.e(TAG, "调整商城容器以避开状态栏失败", e)
        }
    }




    /**
     * 显示退出登录对话框
     */
    private fun showLogoutDialog() {
        val alertDialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("退出登录")
            .setMessage("确定要退出登录吗？")
            .setPositiveButton("确定") { _, _ ->
                // 清除登录状态
                val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                prefs.edit().clear().apply()

                // 跳转到登录页面
                val intent = Intent(this, LoginActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                finish()
            }
            .setNegativeButton("取消", null)
            .create()

        alertDialog.show()
    }

    /**
     * 处理返回键按下事件 - 实现"再按一次退出"功能
     * 在所有页面都生效：首页、商城、消息、我的页面
     */
    override fun onBackPressed() {
        val currentTime = System.currentTimeMillis()

        // 如果在2秒内再次按返回键，退出应用
        if (currentTime - backPressedTime < exitConfirmDelay) {
            // 取消之前的退出提示任务
            backPressHandler.removeCallbacksAndMessages(null)
            // 退出应用
            finish()
            return
        }

        // 第一次按返回键，显示提示
        backPressedTime = currentTime
        showExitConfirmToast()

        // 2秒后重置状态
        backPressHandler.postDelayed({
            backPressedTime = 0
        }, exitConfirmDelay)
    }

    /**
     * 显示退出确认提示
     */
    private fun showExitConfirmToast() {
        showSuccessPill("再按一次退出应用")
    }

    /**
     * 长按作品网格中的视频，显示删除确认弹窗
     */
    private fun deleteVideoFromGrid(video: VideoItem) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_delete_confirm, null)
        val progressBar = dialogView.findViewById<ProgressBar>(R.id.deleteProgressBar)
        val btnCancel = dialogView.findViewById<View>(R.id.btnCancel)
        val btnDelete = dialogView.findViewById<View>(R.id.btnDelete)

        val dialog = AlertDialog.Builder(this, R.style.DeleteConfirmDialog)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        btnCancel?.setOnClickListener { dialog.dismiss() }
        btnDelete?.setOnClickListener {
            progressBar.visibility = View.VISIBLE
            btnCancel?.visibility = View.GONE
            btnDelete?.visibility = View.GONE

            lifecycleScope.launch {
                try {
                    val response = videoApiService.deleteVideo(video.videoId)
                    withContext(Dispatchers.Main) {
                        if (response.isSuccessful) {
                            videoCacheManager.clearVideoCache(video.videoId.toString())

                            val currentVideos = videoGridAdapter.getVideos().toMutableList()
                            val position = currentVideos.indexOfFirst { it.videoId == video.videoId }
                            if (position >= 0) {
                                currentVideos.removeAt(position)
                                videoGridAdapter.setVideos(currentVideos)
                            }

                            dialog.dismiss()
                            UnifiedToast.showCenter(this@MainActivity, "删除成功", ColorTheme.DARK_TRANSPARENT)
                        } else {
                            progressBar.visibility = View.GONE
                            btnCancel?.visibility = View.VISIBLE
                            btnDelete?.visibility = View.VISIBLE
                            UnifiedToast.showCenter(this@MainActivity, "删除失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error deleting video: ${e.message}")
                    withContext(Dispatchers.Main) {
                        progressBar.visibility = View.GONE
                        btnCancel?.visibility = View.VISIBLE
                        btnDelete?.visibility = View.VISIBLE
                        UnifiedToast.showCenter(this@MainActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            }
        }

        dialog.show()
    }

    /**
     * 长按审核tab中的视频，显示删除确认弹窗
     */
    private fun deleteAuditVideoFromGrid(video: VideoItem) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_delete_confirm, null)
        val progressBar = dialogView.findViewById<ProgressBar>(R.id.deleteProgressBar)
        val btnCancel = dialogView.findViewById<View>(R.id.btnCancel)
        val btnDelete = dialogView.findViewById<View>(R.id.btnDelete)

        val dialog = AlertDialog.Builder(this, R.style.DeleteConfirmDialog)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        btnCancel?.setOnClickListener { dialog.dismiss() }
        btnDelete?.setOnClickListener {
            progressBar.visibility = View.VISIBLE
            btnCancel?.visibility = View.GONE
            btnDelete?.visibility = View.GONE

            lifecycleScope.launch {
                try {
                    val response = videoApiService.deleteVideo(video.videoId)
                    withContext(Dispatchers.Main) {
                        if (response.isSuccessful) {
                            videoCacheManager.clearVideoCache(video.videoId.toString())

                            val currentVideos = recommendAdapter.getVideos().toMutableList()
                            val position = currentVideos.indexOfFirst { it.videoId == video.videoId }
                            if (position >= 0) {
                                currentVideos.removeAt(position)
                                recommendAdapter.setVideos(currentVideos)
                            }

                            dialog.dismiss()
                            UnifiedToast.showCenter(this@MainActivity, "删除成功", ColorTheme.DARK_TRANSPARENT)
                        } else {
                            progressBar.visibility = View.GONE
                            btnCancel?.visibility = View.VISIBLE
                            btnDelete?.visibility = View.VISIBLE
                            UnifiedToast.showCenter(this@MainActivity, "删除失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error deleting audit video: ${e.message}")
                    withContext(Dispatchers.Main) {
                        progressBar.visibility = View.GONE
                        btnCancel?.visibility = View.VISIBLE
                        btnDelete?.visibility = View.VISIBLE
                        UnifiedToast.showCenter(this@MainActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            }
        }

        dialog.show()
    }
}