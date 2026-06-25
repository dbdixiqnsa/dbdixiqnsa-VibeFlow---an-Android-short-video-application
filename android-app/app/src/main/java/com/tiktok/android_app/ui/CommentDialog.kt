package com.tiktok.android_app.ui

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.Window
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.adapter.CommentAdapter
import com.tiktok.android_app.model.Comment
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.model.User
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.VideoApiService
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.CommentRequest
import com.tiktok.android_app.network.UserProfileResponse
import com.tiktok.android_app.utils.JwtUtils
import com.tiktok.android_app.utils.BehaviorReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "CommentDialog"

/**
 * 评论弹窗
 * 显示视频评论列表，支持发布新评论
 */
class CommentDialog(
    context: Context,
    private val video: Video,
    private val onCommentSubmit: (String) -> Unit
) : Dialog(context) {

    private lateinit var commentRecyclerView: RecyclerView
    private lateinit var commentEditText: EditText
    private lateinit var closeButton: ImageView
    private lateinit var commentCountText: TextView

    private lateinit var commentAdapter: CommentAdapter
    private var commentList: MutableList<Comment> = mutableListOf()
    private val allTopLevelComments: MutableList<Comment> = mutableListOf()
    private var nextCommentIndex = 0
    private var isLoadingMoreComments = false
    private val loadMoreHandler = Handler(Looper.getMainLooper())

    // API服务
    // 评论API使用user-service（非recommend-service），确保parent_id验证正确
    private val videoApi: VideoApiService by lazy { ApiClient.createService(VideoApiService::class.java) }
    private val userApi: UserApiService by lazy { ApiClient.createService(UserApiService::class.java) }

    // 分页相关
    private var currentPage = 1
    private var totalComments = 0L
    private var isLoadingFromApi = false

    // 缓存当前用户信息
    private var cachedCurrentUser: User? = null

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
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(R.layout.dialog_comment)
        
        initViews()
        setupRecyclerView()
        loadComments()
    }
    
    private fun initViews() {
        commentRecyclerView = findViewById(R.id.commentRecyclerView)
        commentEditText = findViewById(R.id.commentEditText)
        closeButton = findViewById(R.id.closeButton)
        commentCountText = findViewById(R.id.commentCountText)
        
        // 设置评论数量
        commentCountText.text = "${video.commentCount}条评论"
        
        // 设置关闭按钮
        closeButton.setOnClickListener {
            dismiss()
        }
    }
    
    private fun setupRecyclerView() {
        commentAdapter = CommentAdapter(commentList, 
            onLikeClick = { comment ->
                // 处理点赞 - 创建新的Comment对象而不是修改现有对象
                val updatedComment = comment.copy(
                    isLiked = !comment.isLiked,
                    likeCount = if (comment.isLiked) comment.likeCount - 1 else comment.likeCount + 1
                )
                val index = commentList.indexOf(comment)
                if (index != -1) {
                    commentList[index] = updatedComment
                    commentAdapter.notifyItemChanged(index)
                }
            },
            onReplyClick = { comment ->
                // 处理回复
                onCommentClick(comment)
            }
        )
        
        commentRecyclerView.layoutManager = LinearLayoutManager(context)
        commentRecyclerView.adapter = commentAdapter
        commentRecyclerView.addOnScrollListener(paginationScrollListener)
    }
    
    private fun loadComments() {
        // 使用真实API加载评论数据
        currentPage = 1
        commentList.clear()
        commentAdapter.notifyDataSetChanged()
        allTopLevelComments.clear()
        loadCommentsFromApi(currentPage)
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
    
    private fun onCommentClick(comment: Comment) {
        // 处理评论点击事件，比如回复评论
        if (comment.parentId == 0L) {
            // 回复评论
            commentEditText.hint = "回复@${comment.user.nickname}"
        }
    }
    
    /**
     * 添加新评论
     */
    fun addComment(content: String) {
        // 创建新评论 - 使用真实用户信息
        val currentUser = getCurrentUserInfo() ?: User(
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
        )

        val now = java.time.LocalDateTime.now()
        val currentTimeStr = now.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"))
        val newComment = Comment(
            commentId = System.currentTimeMillis(),
            videoId = video.videoId,
            userId = currentUser.userId,
            content = content,
            parentId = 0L,
            replyToUserId = 0L,
            likeCount = 0L,
            replyCount = 0L,
            isLiked = false,
            status = 1,
            createdAt = currentTimeStr,
            updatedAt = currentTimeStr,
            user = currentUser,
            replyToUser = null,
            isLocal = true
        )

        // 先添加到本地UI
        commentList.add(0, newComment)
        commentAdapter.notifyItemInserted(0)
        commentRecyclerView.scrollToPosition(0)
        allTopLevelComments.add(0, newComment)
        nextCommentIndex++

        // 调用API保存评论到数据库
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val commentRequest = CommentRequest(
                    content = content,
                    parent_id = 0,
                    reply_to_user_id = 0
                )
                val response = videoApi.addComment(video.videoId, commentRequest)
                withContext(Dispatchers.Main) {
                    if (!response.isSuccessful) {
                        Log.w(TAG, "Failed to add comment to server")
                    } else {
                        response.body()?.data?.let { result ->
                            // 更新评论ID并标记为已同步
                            newComment.commentId = result.comment_id
                            newComment.isLocal = false
                        }
                        // 上报评论行为
                        BehaviorReporter.reportComment(video.videoId)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error adding comment: ${e.message}")
            }
        }
    }

    override fun dismiss() {
        loadMoreHandler.removeCallbacksAndMessages(null)
        if (this::commentRecyclerView.isInitialized) {
            commentRecyclerView.removeOnScrollListener(paginationScrollListener)
        }
        super.dismiss()
    }

    companion object {
        private const val COMMENTS_PAGE_SIZE = 10
        private const val LOAD_MORE_DELAY_MS = 400L
    }

    /**
     * 获取当前用户ID
     */
    private fun getCurrentUserId(): Long {
        return try {
            val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", "") ?: ""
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
                Log.e(TAG, "Error getting user profile: ${e.message}")
                withContext(Dispatchers.Main) {
                    onResult(null)
                }
            }
        }
    }

    /**
     * 从API加载评论数据
     */
    private fun loadCommentsFromApi(page: Int) {
        if (isLoadingFromApi) return
        isLoadingFromApi = true

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = videoApi.getComments(video.videoId, page, COMMENTS_PAGE_SIZE)
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val body = response.body()
                        val data = body?.data
                        if (data != null) {
                            totalComments = data.total
                            val commentItems = data.comments

                            val comments = commentItems.map { item ->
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
                                // 更新评论数量显示
                                updateCommentCount(totalComments)
                            } else {
                                val startPosition = commentList.size
                                commentList.addAll(comments)
                                commentAdapter.notifyItemRangeInserted(startPosition, comments.size)
                            }

                            isLoadingMoreComments = false
                            isLoadingFromApi = false
                        }
                    } else {
                        // API失败时显示空数据
                        Log.w(TAG, "Failed to load comments")
                        isLoadingMoreComments = false
                        isLoadingFromApi = false
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading comments: ${e.message}")
                withContext(Dispatchers.Main) {
                    isLoadingMoreComments = false
                    isLoadingFromApi = false
                }
            }
        }
    }

    private fun updateCommentCount(count: Long) {
        if (::commentCountText.isInitialized) {
            commentCountText.text = "${count}条评论"
        }
    }
}
