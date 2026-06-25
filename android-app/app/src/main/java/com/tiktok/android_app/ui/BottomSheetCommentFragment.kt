package com.tiktok.android_app.ui

import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import com.tiktok.android_app.LoginActivity
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import com.tiktok.android_app.R
import com.tiktok.android_app.SearchActivity
import com.tiktok.android_app.adapter.CommentAdapter
import com.tiktok.android_app.model.Comment
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.model.User
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.VideoApiService
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.CommentItem
import com.tiktok.android_app.network.CommentRequest
import com.tiktok.android_app.network.CommentResult
import com.tiktok.android_app.network.UserProfileResponse
import com.tiktok.android_app.utils.JwtUtils
import com.tiktok.android_app.utils.BehaviorReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import kotlin.random.Random

/**
 * 底部弹窗评论Fragment
 * 支持从底部向上展开和收回的动画效果
 * 输入框固定在底部，滑动评论列表不会影响输入区域高度
 */
class BottomSheetCommentFragment : BottomSheetDialogFragment() {

    private lateinit var commentRecyclerView: RecyclerView
    private lateinit var commentEditText: EditText
    private lateinit var sendButton: ImageView
    private lateinit var closeButton: ImageView
    private lateinit var commentCountText: TextView
    private lateinit var shareButton: ImageView
    private lateinit var hotSearchContainer: View
    private lateinit var hotSearchKeywordText: TextView

    private lateinit var commentAdapter: CommentAdapter
    private var commentList: MutableList<Comment> = mutableListOf()
    private val allTopLevelComments: MutableList<Comment> = mutableListOf()
    private var nextCommentIndex = 0
    private var isLoadingMoreComments = false
    private val loadMoreHandler = Handler(Looper.getMainLooper())

    private val paginationScrollListener = object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            super.onScrolled(recyclerView, dx, dy)
            if (dy <= 0) {
                return
            }
            val layoutManager = recyclerView.layoutManager as? LinearLayoutManager ?: return
            if (shouldLoadMoreComments(layoutManager)) {
                loadNextCommentPage()
            }
        }
    }

    private val fallbackHotSearchKeywords = listOf("热门", " trending", " Viral", "流行")

    private var video: Video? = null
    private var onCommentSubmit: ((String) -> Unit)? = null
    private var currentHotKeyword: String = ""

    private var bottomSheetBehavior: BottomSheetBehavior<View>? = null
    private var commentSheetInteractionListener: CommentSheetInteractionListener? = null
    private var pendingReplyHint: String? = null
    private var pendingReplyTarget: Comment? = null
    private var currentDraftText: String = ""

    // API and pagination
    // 评论API使用user-service（非recommend-service），确保parent_id验证正确
    private val api: VideoApiService by lazy { ApiClient.createService(VideoApiService::class.java) }
    private val userApi: UserApiService by lazy { ApiClient.createService(UserApiService::class.java) }
    private var currentPage = 1
    private var totalComments = 0L
    private var isLoadingFromApi = false

    // 缓存当前用户信息，避免重复请求
    private var cachedCurrentUser: User? = null

    private fun getCurrentUserId(): Long {
        return try {
            val token = getAuthToken()
            if (token.isNotEmpty()) {
                JwtUtils.getUserIdFromToken(token) ?: 1L
            } else {
                1L
            }
        } catch (e: Exception) {
            1L
        }
    }

    /**
     * 获取当前用户信息（从API获取真实数据）
     * 返回缓存的用户信息
     */
    private fun getCurrentUserInfo(): User? {
        return cachedCurrentUser
    }

    /**
     * 在协程中获取当前用户信息
     */
    private fun fetchCurrentUserInfo(onResult: (User?) -> Unit) {
        // 如果已经有缓存，直接返回
        cachedCurrentUser?.let { onResult(it); return }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = userApi.getUserProfile()
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful && response.body()?.data != null) {
                        val profile = response.body()!!.data!!
                        val user = User(
                            userId = profile.userId,
                            username = profile.username,
                            nickname = profile.nickname ?: profile.username,
                            avatar = profile.avatar ?: "",
                            gender = profile.gender,
                            birthday = profile.birthday ?: "",
                            signature = profile.signature ?: "",
                            followCount = profile.followCount,
                            followerCount = profile.followerCount,
                            videoCount = profile.videoCount,
                            likeCount = profile.likeCount,
                            isFollowed = false,
                            createdAt = profile.createdAt,
                            updatedAt = ""
                        )
                        cachedCurrentUser = user
                        onResult(user)
                    } else {
                        onResult(null)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Error getting user profile: ${e.message}")
                withContext(Dispatchers.Main) {
                    onResult(null)
                }
            }
        }
    }

    private fun getAuthToken(): String {
        val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        return prefs.getString("user_token", "") ?: ""
    }

    companion object {
        private const val TAG = "BottomSheetComment"
        private const val ARG_VIDEO = "video"
        private const val COMMENTS_PAGE_SIZE = 10
        private const val LOAD_MORE_DELAY_MS = 400L
        private const val COMMENT_INPUT_DIALOG_TAG = "CommentInputDialog"
        
        fun newInstance(video: Video, onCommentSubmit: (String) -> Unit): BottomSheetCommentFragment {
            val fragment = BottomSheetCommentFragment()
            val args = Bundle()
            args.putSerializable(ARG_VIDEO, video)
            fragment.arguments = args
            fragment.onCommentSubmit = onCommentSubmit
            return fragment
        }
    }
    
    interface CommentSheetInteractionListener {
        fun onSheetShown() {}
        fun onSheetDismissed() {}
        fun onSheetSlide(offset: Float) {}
        fun onCommentCountUpdated(videoId: Long, commentCount: Long) {}
    }

    fun setCommentSheetInteractionListener(listener: CommentSheetInteractionListener?) {
        commentSheetInteractionListener = listener
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            video = it.getSerializable(ARG_VIDEO) as? Video
        }
    }
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // 直接使用布局文件，输入框已经包含在其中
        return inflater.inflate(R.layout.fragment_bottom_sheet_comment, container, false)
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initViews(view)
        setupRecyclerView()
        loadComments()
        setupBottomSheetBehavior()
        setupAnimations()

        // 预加载当前用户信息
        fetchCurrentUserInfo { user ->
            // 用户信息加载完成，可以更新UI或缓存
        }
    }
    
    override fun onStart() {
        super.onStart()
        commentSheetInteractionListener?.onSheetShown()
    }

    override fun onDestroyView() {
        loadMoreHandler.removeCallbacksAndMessages(null)
        commentRecyclerView.removeOnScrollListener(paginationScrollListener)
        super.onDestroyView()
    }
    
    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        commentSheetInteractionListener?.onSheetDismissed()
    }
    
    private fun initViews(view: View) {
        commentRecyclerView = view.findViewById(R.id.commentRecyclerView)
        hotSearchContainer = view.findViewById(R.id.hotSearchContainer)
        hotSearchKeywordText = view.findViewById(R.id.hotSearchKeywordText)
        commentEditText = view.findViewById(R.id.commentEditText)
        
        // 未登录时禁用输入框
        if (!isLoggedIn()) {
            commentEditText.isEnabled = false
            commentEditText.isClickable = false
            commentEditText.isFocusable = false
        }
        
        sendButton = view.findViewById(R.id.sendButton)
        closeButton = view.findViewById(R.id.closeButton)
        commentCountText = view.findViewById(R.id.commentCountText)
        shareButton = view.findViewById(R.id.shareButton)

        // 使用 videos 表中的 comment_count 作为评论数量的唯一来源
        video?.let {
            totalComments = it.commentCount
            updateCommentCount(totalComments)
        }
        currentHotKeyword = buildHotSearchKeyword()
        hotSearchKeywordText.text = currentHotKeyword
        
        hotSearchContainer.setOnClickListener { openHotSearch(currentHotKeyword) }
        shareButton.setOnClickListener { shareCurrentVideo() }
        closeButton.setOnClickListener { dismiss() }
        setupInlineInputArea()
        
    }
    
    private fun setupRecyclerView() {
        commentAdapter = CommentAdapter(commentList, 
            onLikeClick = { comment ->
                // 处理点赞点击
                onCommentLikeClick(comment)
            },
            onReplyClick = { comment ->
                // 处理回复点击
                onCommentClick(comment)
            }
        )
        
        commentRecyclerView.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = commentAdapter
            
            // 性能优化配置
            setHasFixedSize(true) // 固定大小，提高性能
            setItemViewCacheSize(20) // 增加ViewHolder缓存
            recycledViewPool.setMaxRecycledViews(0, 20) // 设置回收池大小
            
            // 预加载优化
            (layoutManager as? LinearLayoutManager)?.apply {
                // 设置预加载距离，提前加载更多item
                initialPrefetchItemCount = 4
            }
            
            // 启用嵌套滑动，让RecyclerView能正确处理滑动事件
            isNestedScrollingEnabled = true
            // 设置滑动条
            scrollBarStyle = View.SCROLLBARS_OUTSIDE_OVERLAY
            
            // 额外的性能优化
            setDrawingCacheEnabled(false) // 禁用绘制缓存，减少内存占用
            setScrollingTouchSlop(RecyclerView.TOUCH_SLOP_PAGING) // 优化触摸滑动
            overScrollMode = View.OVER_SCROLL_NEVER // 禁用过度滚动效果
            
            // 添加优化的滑动监听，减少性能开销
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                private var lastScrollY = 0
                private var swipeThreshold = 100 // 滑动阈值
                private var isSwipeUpStarted = false
                private var isSwipeDownStarted = false
                private var startScrollY = 0
                private var isAtTop = false
                private var isTopReadyForDismiss = false
                private var lastScrollTime = 0L
                private val scrollThrottleMs = 16L // 16ms节流，约60fps
                
                // 缓存布局管理器，避免重复获取
                private val layoutManager: LinearLayoutManager? by lazy {
                    commentRecyclerView.layoutManager as? LinearLayoutManager
                }
                
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    super.onScrollStateChanged(recyclerView, newState)
                    
                    when (newState) {
                        RecyclerView.SCROLL_STATE_IDLE -> {
                            updateTopState()
                            isTopReadyForDismiss = isAtTop
                            
                            if (isAtTop) {
                                val totalSwipeDistance = Math.abs(startScrollY - lastScrollY)
                                
                                // 检查向上滑动关闭
                                if (isSwipeUpStarted && totalSwipeDistance > swipeThreshold) {
                                    dismiss()
                                }
                                // 检查向下滑动关闭
                                else if (isSwipeDownStarted && totalSwipeDistance > swipeThreshold) {
                                    dismiss()
                                }
                            }
                            
                            // 重置滑动状态
                            isSwipeUpStarted = false
                            isSwipeDownStarted = false
                        }
                        RecyclerView.SCROLL_STATE_DRAGGING -> {
                            if (!isAtTop) {
                                isTopReadyForDismiss = false
                            }
                        }
                    }
                }
                
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)
                    
                    // 节流处理，避免过于频繁的计算
                    val currentTime = System.currentTimeMillis()
                    if (currentTime - lastScrollTime < scrollThrottleMs) {
                        return
                    }
                    lastScrollTime = currentTime
                    
                    // 记录滑动距离
                    lastScrollY += dy
                    
                    // 只在顶部时进行滑动方向检测，减少不必要的计算
                    if (isAtTop || dy != 0) {
                        updateTopState()
                        
                        if (isAtTop) {
                            if (!isTopReadyForDismiss) {
                                // 需要先停止滑动一次，才允许启动关闭手势
                                return
                            }
                            
                            if (dy < 0) { // 向上滑动
                                if (!isSwipeUpStarted) {
                                    isSwipeUpStarted = true
                                    isSwipeDownStarted = false
                                    startScrollY = lastScrollY
                                }
                            } else if (dy > 0) { // 向下滑动
                                if (!isSwipeDownStarted) {
                                    isSwipeDownStarted = true
                                    isSwipeUpStarted = false
                                    startScrollY = lastScrollY
                                }
                            }
                        } else {
                            // 如果不在顶部，重置所有滑动状态
                            isSwipeUpStarted = false
                            isSwipeDownStarted = false
                            isTopReadyForDismiss = false
                        }
                    }
                }
                
                // 优化的顶部状态检查方法
                private fun updateTopState() {
                    val lm = layoutManager ?: return
                    val firstVisiblePosition = lm.findFirstVisibleItemPosition()
                    
                    // 优化：只在必要时查找视图
                    if (firstVisiblePosition == 0) {
                        val firstVisibleView = lm.findViewByPosition(0)
                        val topOffset = firstVisibleView?.top ?: 0
                        isAtTop = topOffset >= 0
                    } else {
                        isAtTop = false
                    }
                }
            })
            
            // 移除触摸监听器，改用ItemTouchHelper来处理滑动关闭
            // 这样可以避免与RecyclerView的滑动冲突
        }
        commentRecyclerView.addOnScrollListener(paginationScrollListener)
    }

    private fun loadComments() {
        video?.let { video ->
            // 从API获取真实评论数据
            currentPage = 1
            commentList.clear()
            allTopLevelComments.clear()
            commentAdapter.notifyDataSetChanged()
            isLoadingMoreComments = false
            loadCommentsFromApi(video.videoId, currentPage)
        }
    }

    private fun loadCommentsFromApi(videoId: Long, page: Int) {
        if (isLoadingFromApi) return
        isLoadingFromApi = true

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = api.getComments(videoId, page, COMMENTS_PAGE_SIZE)
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val body = response.body()
                        val data = body?.data
                        if (data != null) {
                            val commentItems = data.comments

                            // 转换为Comment模型
                            val comments = commentItems.map { item ->
                                // Debug日志：记录从API加载的评论信息
                                Log.d(TAG, "LOAD: commentId=${item.commentId}, parentId=${item.parentId}, content=${item.content.take(20)}")
                                
                                val user = User(
                                    userId = item.userId,
                                    username = item.username ?: "",
                                    nickname = item.nickname ?: "",
                                    avatar = item.avatar ?: "",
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

                                // 转换回复
                                val replies = item.replies?.map { reply ->
                                    // Debug日志：记录从API加载的回复信息
                                    Log.d(TAG, "  LOAD-REPLY: commentId=${reply.commentId}, parentId=${reply.parentId}")
                                    
                                    val replyUser = User(
                                        userId = reply.userId,
                                        username = reply.username ?: "",
                                        nickname = reply.nickname ?: "",
                                        avatar = reply.avatar ?: "",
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
                                    Comment(
                                        commentId = reply.commentId,
                                        videoId = reply.videoId,
                                        userId = reply.userId,
                                        content = reply.content,
                                        parentId = reply.parentId,
                                        replyToUserId = reply.replyToUserId ?: 0L,
                                        likeCount = reply.likeCount,
                                        replyCount = reply.replyCount,
                                        status = reply.status,
                                        createdAt = reply.createdAt,
                                        updatedAt = reply.updatedAt,
                                        user = replyUser,
                                        replyToUser = null,
                                        isLiked = reply.isLiked,
                                        location = reply.location,
                                        isLocal = false
                                    )
                                }?.toMutableList() ?: mutableListOf()

                                Comment(
                                    commentId = item.commentId,
                                    videoId = item.videoId,
                                    userId = item.userId,
                                    content = item.content,
                                    parentId = item.parentId,
                                    replyToUserId = item.replyToUserId ?: 0L,
                                    likeCount = item.likeCount,
                                    replyCount = item.replyCount,
                                    status = item.status,
                                    createdAt = item.createdAt,
                                    updatedAt = item.updatedAt,
                                    user = user,
                                    replyToUser = null,
                                    isLiked = item.isLiked,
                                    location = item.location,
                                    replies = replies,
                                    isLocal = false
                                )
                            }

                            if (page == 1) {
                                allTopLevelComments.clear()
                                allTopLevelComments.addAll(comments)
                                commentList.clear()
                                commentList.addAll(comments)
                                commentAdapter.notifyDataSetChanged()
                                // 不再依赖评论列表接口返回的总数，评论数量仅由 videos 表中的 comment_count 提供
                                // 保持当前的 totalComments（来源于 video.commentCount 或后端更新）
                                updateCommentCount(totalComments)
                                video?.let { currentVideo ->
                                    commentSheetInteractionListener?.onCommentCountUpdated(currentVideo.videoId, totalComments)
                                }
                            } else {
                                val startPosition = commentList.size
                                commentList.addAll(comments)
                                commentAdapter.notifyItemRangeInserted(startPosition, comments.size)
                            }

                            isLoadingMoreComments = false
                            isLoadingFromApi = false
                        }
                    } else {
                        // API失败时显示空数据，不使用模拟数据
                        Log.w(TAG, "Failed to load comments, code=${response.code()}, message=${response.message()}")
                        isLoadingMoreComments = false
                        isLoadingFromApi = false
                        commentAdapter.notifyDataSetChanged()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading comments: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    // 发生异常时显示空数据，不使用模拟数据
                    isLoadingMoreComments = false
                    isLoadingFromApi = false
                    commentAdapter.notifyDataSetChanged()
                }
            }
        }
    }

    private fun loadEmptyComments() {
        video?.let { video ->
            allTopLevelComments.clear()
            commentList.clear()
            nextCommentIndex = 0
            isLoadingMoreComments = false
            isLoadingFromApi = false
            commentAdapter.notifyDataSetChanged()
        }
    }

    private fun loadNextCommentPage(showLoadingIndicator: Boolean = true) {
        if (isLoadingMoreComments) {
            return
        }
        if (!hasMoreComments()) {
            commentAdapter.setLoadingFooterVisible(false)
            return
        }
        isLoadingMoreComments = true
        if (showLoadingIndicator) {
            commentAdapter.setLoadingFooterVisible(true)
        } else {
            commentAdapter.setLoadingFooterVisible(false)
        }

        val loadRunnable = {
            val endIndex = (nextCommentIndex + COMMENTS_PAGE_SIZE).coerceAtMost(allTopLevelComments.size)
            val newItems = ArrayList(allTopLevelComments.subList(nextCommentIndex, endIndex))
            val insertStart = commentList.size
            commentList.addAll(newItems)
            if (newItems.isNotEmpty()) {
                commentAdapter.notifyItemRangeInserted(insertStart, newItems.size)
            }
            nextCommentIndex = endIndex
            isLoadingMoreComments = false
            commentAdapter.setLoadingFooterVisible(false)
        }

        if (showLoadingIndicator) {
            loadMoreHandler.postDelayed(loadRunnable, LOAD_MORE_DELAY_MS)
        } else {
            loadRunnable()
        }
    }

    private fun shouldLoadMoreComments(layoutManager: LinearLayoutManager): Boolean {
        if (!hasMoreComments() || isLoadingMoreComments) {
            return false
        }
        val lastVisible = layoutManager.findLastVisibleItemPosition()
        val totalItems = commentAdapter.itemCount
        if (totalItems <= 0) {
            return false
        }
        val footerOffset = if (commentAdapter.isLoadingFooterVisible()) 2 else 1
        val triggerPosition = (totalItems - footerOffset).coerceAtLeast(0)
        return lastVisible >= triggerPosition
    }

    private fun hasMoreComments(): Boolean = nextCommentIndex < allTopLevelComments.size
    
    /**
     * 已禁用的调试函数
     * 原来用于解决时间戳被误用为评论ID的问题
     * 现在通过在 onCommentClick 中禁止回复本地评论来解决
     */
    @Deprecated("Use onCommentClick check instead")
    private fun findRealCommentId(target: Comment): Long? {
        // Function body kept for reference but never called
        return null
    }

    private fun setupInlineInputArea() {
        commentEditText.apply {
            // 未登录时保持禁用状态，点击跳转登录页
            if (isLoggedIn()) {
                isFocusable = false
                isFocusableInTouchMode = false
                isCursorVisible = false
                setOnClickListener { openCommentInputDialog() }
            } else {
                setOnClickListener {
                    // 未登录时点击跳转登录页
                    UnifiedToast.showInfo(requireContext(), "请先登录后再发表评论", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                    val intent = Intent(requireContext(), LoginActivity::class.java)
                    startActivity(intent)
                }
            }
        }
        sendButton.setOnClickListener { handleInlineSendAction() }
        updateInlineInputHint()
        applyDraftToInlineInput()
    }
    
    private fun openCommentInputDialog(initialText: String? = null) {
        if (!isAdded) return
        val existingDialog = parentFragmentManager.findFragmentByTag(COMMENT_INPUT_DIALOG_TAG)
        if (existingDialog != null) {
            return
        }
        val hint = pendingReplyHint ?: getString(R.string.comment_guideline_tip)
        val dialogInitialText = initialText ?: currentDraftText.takeIf { it.isNotEmpty() }
        val dialog = CommentInputDialogFragment.newInstance(hint, dialogInitialText)
        dialog.setOnSendListener { content ->
            addComment(content)
            pendingReplyHint = null
            updateInlineInputHint()
        }
        dialog.setOnDraftChangedListener { draft ->
            handleDraftUpdated(draft)
        }
        dialog.setOnDialogDismissListener {
            pendingReplyHint = null
            updateInlineInputHint()
        }
        dialog.show(parentFragmentManager, COMMENT_INPUT_DIALOG_TAG)
    }

    /**
     * 检查用户是否已登录
     * @return true 表示已登录，false 表示未登录
     */
    private fun isLoggedIn(): Boolean {
        val token = getAuthToken()
        return token.isNotEmpty()
    }

    /**
     * 处理发送评论动作
     * 未登录用户会跳转到登录页面
     */
    private fun handleInlineSendAction() {
        // 检查登录状态
        if (!isLoggedIn()) {
            // 未登录，跳转到登录页面
            UnifiedToast.showInfo(requireContext(), "请先登录后再发表评论", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
            val intent = Intent(requireContext(), LoginActivity::class.java)
            startActivity(intent)
            return
        }

        val draftToSubmit = currentDraftText.trim()
        if (draftToSubmit.isEmpty()) {
            openCommentInputDialog()
            return
        }
        addComment(draftToSubmit)
        currentDraftText = ""
        pendingReplyHint = null
        applyDraftToInlineInput()
        updateInlineInputHint()
    }
    
    private fun onCommentClick(comment: Comment) {
        // 【关键修复】当发现是本地评论时，尝试获取真实ID后继续回复流程
        val isLocalComment = comment.isLocal
        val commentIdStr = comment.commentId.toString()
        val isTimestampLikeId = commentIdStr.length >= 13 && commentIdStr.startsWith("1775")
        
        if (isLocalComment || isTimestampLikeId) {
            Log.w(TAG, "检测到本地评论，尝试获取真实ID: commentId=${comment.commentId}")
            // 尝试从评论列表中查找已同步的同内容评论
            val syncedComment = findSyncedCommentByContent(comment)
            if (syncedComment != null) {
                Log.d(TAG, "找到已同步的评论: id=${syncedComment.commentId}")
                // 使用已同步的评论继续回复流程
                performReply(syncedComment)
            } else {
                // 如果找不到已同步的评论，尝试刷新评论列表后再次查找
                refreshCommentsAndRetryReply(comment)
            }
            return
        }
        
        // 正常流程：评论已有正确ID
        performReply(comment)
    }
    
    /**
     * 根据评论内容在列表中查找已同步的评论
     */
    private fun findSyncedCommentByContent(localComment: Comment): Comment? {
        val targetContent = localComment.content
        val targetUserId = localComment.user.userId
        
        // 在顶级评论列表中查找
        for (c in allTopLevelComments) {
            if (c.commentId != localComment.commentId && 
                c.content == targetContent && 
                c.user.userId == targetUserId &&
                !c.isLocal) {
                return c
            }
        }
        
        // 在回复列表中查找
        for (c in commentList) {
            for (reply in c.replies) {
                if (reply.commentId != localComment.commentId &&
                    reply.content == targetContent &&
                    reply.user.userId == targetUserId &&
                    !reply.isLocal) {
                    return reply
                }
            }
        }
        
        return null
    }
    
    /**
     * 刷新评论列表，然后尝试找到该评论进行回复
     */
    private fun refreshCommentsAndRetryReply(originalComment: Comment) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val videoId = video?.videoId ?: return@launch
                val response = api.getComments(videoId, 1, 100)
                
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        response.body()?.data?.comments?.let { serverCommentItems ->
                            // 在服务器返回的评论中查找匹配的评论
                            val syncedComment = findMatchingCommentFromItems(serverCommentItems, originalComment)
                            if (syncedComment != null) {
                                Log.d(TAG, "刷新后找到已同步评论: id=${syncedComment.commentId}")
                                // 更新本地列表中的评论
                                updateLocalCommentWithSynced(originalComment, syncedComment)
                                // 继续回复流程
                                performReply(syncedComment)
                            } else {
                                UnifiedToast.showInfo(requireContext(), "无法获取评论ID，请稍后重试", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                            }
                        }
                    } else {
                                UnifiedToast.showInfo(requireContext(), "获取评论失败", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "刷新评论失败: ${e.message}")
                withContext(Dispatchers.Main) {
                                UnifiedToast.showInfo(requireContext(), "获取评论失败: ${e.message}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }
    
    /**
     * 在服务器评论列表（CommentItem）中查找匹配的评论
     */
    private fun findMatchingCommentFromItems(serverCommentItems: List<CommentItem>, localComment: Comment): Comment? {
        val targetContent = localComment.content
        val targetUserId = localComment.user.userId
        val targetParentId = localComment.parentId
        
        for (item in serverCommentItems) {
            if (item.content == targetContent && 
                item.userId == targetUserId &&
                item.parentId == targetParentId) {
                // 转换为 Comment 对象
                return convertCommentItemToComment(item)
            }
            // 也在回复中查找
            item.replies?.let { replies ->
                for (reply in replies) {
                    if (reply.content == targetContent &&
                        reply.userId == targetUserId &&
                        reply.parentId == targetParentId) {
                        return convertCommentItemToComment(reply)
                    }
                }
            }
        }
        return null
    }
    
    /**
     * 将 CommentItem 转换为 Comment
     */
    private fun convertCommentItemToComment(item: CommentItem): Comment {
        val user = User(
            userId = item.userId,
            username = item.username ?: "",
            nickname = item.nickname ?: "",
            avatar = item.avatar ?: "",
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
        
        // 转换回复列表
        val replies = item.replies?.map { reply ->
            val replyUser = User(
                userId = reply.userId,
                username = reply.username ?: "",
                nickname = reply.nickname ?: "",
                avatar = reply.avatar ?: "",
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
            val replyToUserForReply = if (reply.replyToUserId != null) {
                User(userId = reply.replyToUserId, username = "", nickname = "", avatar = "", gender = 0, birthday = "", signature = "", followCount = 0L, followerCount = 0L, videoCount = 0L, likeCount = 0L, isFollowed = false, createdAt = "", updatedAt = "")
            } else null
            Comment(
                commentId = reply.commentId,
                videoId = reply.videoId,
                userId = reply.userId,
                content = reply.content,
                parentId = reply.parentId,
                replyToUserId = reply.replyToUserId ?: 0L,
                likeCount = reply.likeCount,
                replyCount = reply.replyCount,
                status = reply.status,
                createdAt = reply.createdAt,
                updatedAt = reply.updatedAt,
                user = replyUser,
                replyToUser = replyToUserForReply,
                isLiked = reply.isLiked,
                location = reply.location
            )
        }?.toMutableList() ?: mutableListOf()
        
        val replyToUser = if (item.replyToUserId != null) {
            User(userId = item.replyToUserId, username = "", nickname = "", avatar = "", gender = 0, birthday = "", signature = "", followCount = 0L, followerCount = 0L, videoCount = 0L, likeCount = 0L, isFollowed = false, createdAt = "", updatedAt = "")
        } else null
        
        return Comment(
            commentId = item.commentId,
            videoId = item.videoId,
            userId = item.userId,
            content = item.content,
            parentId = item.parentId,
            replyToUserId = item.replyToUserId ?: 0L,
            likeCount = item.likeCount,
            replyCount = item.replyCount,
            status = item.status,
            createdAt = item.createdAt,
            updatedAt = item.updatedAt,
            user = user,
            replyToUser = replyToUser,
            isLiked = item.isLiked,
            location = item.location,
            replies = replies
        )
    }
    
    /**
     * 用已同步的评论数据更新本地评论
     */
    private fun updateLocalCommentWithSynced(localComment: Comment, syncedComment: Comment) {
        localComment.commentId = syncedComment.commentId
        localComment.isLocal = false
        
        // 更新 pendingReplyTarget
        if (pendingReplyTarget === localComment) {
            pendingReplyTarget = localComment
        }
        
        // 刷新UI
        val index = commentList.indexOf(localComment)
        if (index >= 0) {
            commentAdapter.notifyItemChanged(index)
        }
    }
    
    /**
     * 执行回复评论的核心逻辑
     */
    private fun performReply(comment: Comment) {
        // 保存待回复目标
        pendingReplyTarget = comment
        Log.d(TAG, "onCommentClick: 回复评论 ID=${comment.commentId}, 用户=${comment.user.nickname}")
        
        // 提示文案使用被回复用户昵称
        pendingReplyHint = getString(R.string.comment_reply_hint, comment.user.nickname)
        updateInlineInputHint()
        val mentionText = "@${comment.user.nickname} "
        openCommentInputDialog(mentionText)
    }
    
    private fun onCommentLikeClick(comment: Comment) {
        val isCurrentlyLiked = comment.isLiked
        val delta = if (isCurrentlyLiked) -1 else 1
        val updatedCount = (comment.likeCount + delta).coerceAtLeast(0L)
        val updatedComment = comment.copy(
            likeCount = updatedCount,
            isLiked = !isCurrentlyLiked
        )

        if (comment.parentId == 0L) {
            updateTopLevelComment(updatedComment)
        } else {
            updateReplyComment(updatedComment)
        }
    }

    /**
     * 移除本地显示的评论（当服务器请求失败时调用）
     */
    private fun removeLocalComment(comment: Comment) {
        if (comment.parentId == 0L) {
            val index = commentList.indexOfFirst { it.commentId == comment.commentId }
            if (index != -1) {
                commentList.removeAt(index)
                commentAdapter.notifyItemRemoved(index)
                allTopLevelComments.removeAll { it.commentId == comment.commentId }
                nextCommentIndex--
                totalComments--
                updateCommentCount(totalComments)
            }
        } else {
            val parentIndex = commentList.indexOfFirst { it.commentId == comment.parentId }
            if (parentIndex != -1) {
                val parentComment = commentList[parentIndex]
                val replyIndex = parentComment.replies.indexOfFirst { it.commentId == comment.commentId }
                if (replyIndex != -1) {
                    parentComment.replies.removeAt(replyIndex)
                    val updatedParent = parentComment.copy(replyCount = (parentComment.replyCount - 1).coerceAtLeast(0))
                    commentList[parentIndex] = updatedParent
                    commentAdapter.notifyItemChanged(parentIndex)
                }
            }
        }
    }

    private fun updateTopLevelComment(updated: Comment) {
        val index = commentList.indexOfFirst { it.commentId == updated.commentId }
        if (index == -1) {
            return
        }
        commentList[index] = updated

        val allIndex = allTopLevelComments.indexOfFirst { it.commentId == updated.commentId }
        if (allIndex != -1) {
            allTopLevelComments[allIndex] = updated
        }

        commentAdapter.notifyItemChanged(index)
    }

    private fun updateReplyComment(updatedReply: Comment) {
        val parentIndex = commentList.indexOfFirst { it.commentId == updatedReply.parentId }
        if (parentIndex == -1) {
            return
        }

        val parentComment = commentList[parentIndex]
        val replyIndex = parentComment.replies.indexOfFirst { it.commentId == updatedReply.commentId }
        if (replyIndex == -1) {
            return
        }

        parentComment.replies[replyIndex] = updatedReply
        syncReplyToAllComments(updatedReply)
        commentAdapter.notifyItemChanged(parentIndex)
    }

    private fun syncReplyToAllComments(updatedReply: Comment) {
        val parentIndex = allTopLevelComments.indexOfFirst { it.commentId == updatedReply.parentId }
        if (parentIndex == -1) {
            return
        }
        val parent = allTopLevelComments[parentIndex]
        val replyIndex = parent.replies.indexOfFirst { it.commentId == updatedReply.commentId }
        if (replyIndex == -1) {
            return
        }
        parent.replies[replyIndex] = updatedReply
    }
    
    /**
     * 添加新评论
     * 注意：只使用从服务器获取的真实评论ID，不使用本地临时ID
     */
    private fun addComment(content: String) {
        video?.let { video ->
            // 决定新评论的 parentId 与 replyToUser（支持回复顶级或回复子评论）
            val target = pendingReplyTarget
            val (parentId, replyToUserId, replyToUser) = if (target != null) {
                // 回复评论，使用真实的数据库评论ID
                if (target.parentId == 0L) {
                    Triple(target.commentId, target.userId, target.user)
                } else {
                    Triple(target.parentId, target.userId, target.user)
                }
            } else {
                Triple(0L, 0L, null)
            }
            
            // 立即显示到UI需要本地临时ID
            val now = java.time.LocalDateTime.now()
            val currentTimeStr = now.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"))
            var newComment = Comment(
                commentId = System.currentTimeMillis(), // 本地临时ID，仅用于UI立即显示
                videoId = video.videoId,
                userId = getCurrentUserId(),
                content = content,
                parentId = parentId,
                replyToUserId = replyToUserId,
                likeCount = 0L,
                replyCount = 0L,
                isLiked = false,
                status = 1,
                createdAt = currentTimeStr,
                updatedAt = currentTimeStr,
                user = getCurrentUserInfo() ?: User(
                    userId = getCurrentUserId(),
                    username = "用户${getCurrentUserId()}",
                    nickname = "用户${getCurrentUserId()}",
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
                replyToUser = replyToUser,
                isLocal = true
            )

            // 调用API保存评论到服务器
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val commentRequest = CommentRequest(
                        content = content,
                        user_id = getCurrentUserId(),
                        parent_id = parentId,
                        reply_to_user_id = replyToUserId
                    )
                    Log.d(TAG, "addComment: videoId=${video.videoId}, request=$commentRequest")

                    val response = api.addComment(video.videoId, commentRequest)
                    Log.d(TAG, "addComment: videoId=${video.videoId}, parentId=${commentRequest.parent_id}, code=${response.code()}")

                    withContext(Dispatchers.Main) {
                        if (!response.isSuccessful) {
                            Log.w(TAG, "Failed to add comment to server")
                            // 发送失败，移除本地显示的评论
                            removeLocalComment(newComment)
                        } else {
                            response.body()?.data?.let { result ->
                                // 更新本地评论为真实ID，isLocal标记为false表示已同步
                                newComment.commentId = result.comment_id
                                newComment.isLocal = false
                                
                                // 【关键修复】同步更新 pendingReplyTarget 指向的对象
                                // 这样用户可以立即回复刚发表的评论
                                if (pendingReplyTarget === newComment) {
                                    pendingReplyTarget = newComment
                                    Log.d(TAG, "已更新 pendingReplyTarget 指向同步后的评论对象")
                                }
                                
                                // 【关键】通知 Adapter 刷新该评论项，更新 UI 显示真实 ID
                                val updatedIndex = commentList.indexOf(newComment)
                                if (updatedIndex >= 0) {
                                    commentAdapter.notifyItemChanged(updatedIndex)
                                    Log.d(TAG, "通知 Adapter 刷新评论 index=$updatedIndex, newId=${result.comment_id}")
                                }
                                
                                // 使用后端返回的 videos.comment_count 更新本地和首页的评论数
                                totalComments = result.comment_count
                                updateCommentCount(totalComments)
                                video.commentCount = result.comment_count
                                commentSheetInteractionListener?.onCommentCountUpdated(video.videoId, result.comment_count)
                            }
                            // 上报评论行为
                            BehaviorReporter.reportComment(video.videoId)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error adding comment: ${e.message}")
                    withContext(Dispatchers.Main) {
                        removeLocalComment(newComment)
                    }
                }
            }

            // 更新本地UI
            if (parentId == 0L) {
                // 普通顶级评论，插入到顶级列表头部
                commentList.add(0, newComment)
                commentAdapter.notifyItemInserted(0)
                commentRecyclerView.scrollToPosition(0)
                allTopLevelComments.add(0, newComment)
                nextCommentIndex++
                // 更新评论数
                totalComments++
                updateCommentCount(totalComments)
            } else {
                // 回复评论，插入到对应顶级评论的回复列表中
                val parentIndex = commentList.indexOfFirst { it.commentId == parentId }
                if (parentIndex != -1) {
                    val parentComment = commentList[parentIndex]
                    parentComment.replies.add(0, newComment)

                    val updatedParent = parentComment.copy(replyCount = parentComment.replyCount + 1)
                    commentList[parentIndex] = updatedParent

                    val allParentIndex = allTopLevelComments.indexOfFirst { it.commentId == parentId }
                    if (allParentIndex != -1) {
                        allTopLevelComments[allParentIndex] = updatedParent
                    }

                    commentAdapter.notifyItemChanged(parentIndex)
                    commentAdapter.expandRepliesFor(parentId, minCount = 1)
                    commentRecyclerView.post {
                        commentRecyclerView.scrollToPosition(parentIndex)
                    }
                } else {
                    commentList.add(0, newComment)
                    commentAdapter.notifyItemInserted(0)
                    allTopLevelComments.add(0, newComment)
                    nextCommentIndex++
                }
            }

            // 清理 pending 回复状态
            pendingReplyTarget = null
            pendingReplyHint = null
            updateInlineInputHint()

            // 调用回调
            onCommentSubmit?.invoke(content)
        }
    }

    private fun updateInlineInputHint() {
        commentEditText.hint = if (isLoggedIn()) {
            pendingReplyHint ?: getString(R.string.comment_guideline_tip)
        } else {
            getString(R.string.comment_input_hint)
        }
    }

    private fun handleDraftUpdated(draft: String) {
        currentDraftText = draft
        applyDraftToInlineInput()
        updateInlineInputHint()
    }

    private fun applyDraftToInlineInput() {
        if (!this::commentEditText.isInitialized) return
        if (currentDraftText.isNotEmpty()) {
            if (commentEditText.text?.toString() != currentDraftText) {
                commentEditText.setText(currentDraftText)
            }
        } else if (!commentEditText.text.isNullOrEmpty()) {
            commentEditText.text?.clear()
        }
        updateInlineSendButtonState()
    }

    private fun updateInlineSendButtonState() {
        if (!this::sendButton.isInitialized) return
        val context = context ?: return
        val hasInput = currentDraftText.isNotBlank()
        sendButton.isEnabled = hasInput
        sendButton.alpha = if (hasInput) 1f else 0.5f
        val tintColorRes = if (hasInput) android.R.color.white else R.color.text_hint
        val tintColor = ContextCompat.getColor(context, tintColorRes)
        sendButton.imageTintList = ColorStateList.valueOf(tintColor)
    }
    
    private fun setupAnimations() {
        // 设置底部弹窗的动画
        dialog?.window?.let { window ->
            window.attributes.windowAnimations = R.style.BottomSheetAnimation
        }
    }
    
    /**
     * 设置BottomSheet行为 - 简化为固定70%高度
     */
    private fun setupBottomSheetBehavior() {
        dialog?.let { dialog ->
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let { sheet ->
                setupBottomSheetAppearance(sheet)
                bottomSheetBehavior = BottomSheetBehavior.from(sheet)
                
                ViewCompat.setOnApplyWindowInsetsListener(sheet) { view, insets ->
                    val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
                    view.setPadding(
                        view.paddingLeft,
                        view.paddingTop,
                        view.paddingRight,
                        imeInsets.bottom
                    )
                    insets
                }
                ViewCompat.requestApplyInsets(sheet)
                
                // 计算70%屏幕高度
                val screenHeight = resources.displayMetrics.heightPixels
                val fixedHeight = (screenHeight * 0.7f).toInt()
                
                bottomSheetBehavior?.apply {
                    peekHeight = fixedHeight
                    maxHeight = fixedHeight
                    state = BottomSheetBehavior.STATE_EXPANDED
                    isDraggable = true
                    isHideable = true
                    skipCollapsed = true // 跳过折叠状态
                    
                    // 简化的状态监听
                    addBottomSheetCallback(object : BottomSheetBehavior.BottomSheetCallback() {
                        override fun onStateChanged(bottomSheet: View, newState: Int) {
                            if (newState == BottomSheetBehavior.STATE_HIDDEN) {
                                dismiss()
                            }
                        }
                        
                        override fun onSlide(bottomSheet: View, slideOffset: Float) {
                            commentSheetInteractionListener?.onSheetSlide(slideOffset)
                        }
                    })
                }
            }
        }
    }
    
    private fun setupBottomSheetAppearance(sheet: View) {
        val context = context ?: return
        val cornerRadius = resources.getDimension(R.dimen.comment_sheet_corner_radius)
        val backgroundColor = ContextCompat.getColor(context, R.color.comment_sheet_background)
        val shapeAppearanceModel = ShapeAppearanceModel.Builder()
            .setTopLeftCorner(CornerFamily.ROUNDED, cornerRadius)
            .setTopRightCorner(CornerFamily.ROUNDED, cornerRadius)
            .build()
        val materialShapeDrawable = MaterialShapeDrawable(shapeAppearanceModel).apply {
            fillColor = ColorStateList.valueOf(backgroundColor)
            elevation = sheet.elevation
        }
        sheet.background = materialShapeDrawable
    }

    private fun updateCommentCount(count: Long) {
        if (::commentCountText.isInitialized) {
            commentCountText.text = "${count}条评论"
        }
    }

    // 导入UnifiedToast用于替换系统Toast

    private fun buildHotSearchKeyword(): String {
        // tags 已经是 List<String> 类型
        val tagsList = video?.tags ?: emptyList()
        return when {
            tagsList.isNotEmpty() -> {
                val index = Random.nextInt(tagsList.size)
                tagsList[index]
            }
            fallbackHotSearchKeywords.isNotEmpty() -> {
                val index = Random.nextInt(fallbackHotSearchKeywords.size)
                fallbackHotSearchKeywords[index]
            }
            else -> getString(R.string.comment_search_hot)
        }
    }
    
    private fun openHotSearch(keyword: String) {
        startActivity(SearchActivity.newIntent(requireContext(), keyword))
    }
    
    private fun shareCurrentVideo() {
        val title = video?.title ?: ""
        context?.let {
            val message = if (title.isNotEmpty()) {
                "分享视频：$title"
            } else {
                "分享当前视频"
            }
            UnifiedToast.showCenter(it, message, ColorTheme.DARK_TRANSPARENT)
        }
    }

    /**
     * 解析 JSON 字符串格式的 tags 为列表
     * @param tagsJson JSON 字符串或 null
     * @return 标签列表
     */
    private fun parseTagsFromJson(tagsJson: String?): List<String> {
        if (tagsJson.isNullOrBlank()) {
            return emptyList()
        }

        return try {
            val jsonArray = JSONArray(tagsJson)
            val tagsList = mutableListOf<String>()
            for (i in 0 until jsonArray.length()) {
                tagsList.add(jsonArray.getString(i))
            }
            tagsList
        } catch (e: Exception) {
            emptyList()
        }
    }
}
