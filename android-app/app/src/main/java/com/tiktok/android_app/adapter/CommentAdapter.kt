package com.tiktok.android_app.adapter

import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.model.Comment
import com.tiktok.android_app.ui.components.CommentItemView
import com.tiktok.android_app.utils.TimeFormatter

class CommentAdapter(
    private val comments: List<Comment>,
    private val onLikeClick: (Comment) -> Unit,
    private val onReplyClick: (Comment) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val VIEW_TYPE_COMMENT = 0
        private const val VIEW_TYPE_LOADING = 1
    }

    private val replyDisplayStates = mutableMapOf<Long, ReplyDisplayState>()
    private val maxRepliesPerLoad = 5
    private val simulatedReplyLoadDelayMs = 600L
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isLoadingFooterVisible = false

    private data class ReplyDisplayState(
        var displayedCount: Int = 0,
        var isLoading: Boolean = false
    )

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_LOADING -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(com.tiktok.android_app.R.layout.item_comment_loading_footer, parent, false)
                LoadingViewHolder(view)
            }
            else -> {
                val commentItemView = CommentItemView(parent.context)
                CommentViewHolder(commentItemView)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is CommentViewHolder && position < comments.size) {
            val comment = comments[position]
            holder.bind(comment)
        }
    }

    override fun getItemCount(): Int = comments.size + if (isLoadingFooterVisible) 1 else 0

    override fun getItemViewType(position: Int): Int {
        return if (position >= comments.size) VIEW_TYPE_LOADING else VIEW_TYPE_COMMENT
    }

    fun setLoadingFooterVisible(visible: Boolean) {
        if (isLoadingFooterVisible == visible) {
            return
        }
        isLoadingFooterVisible = visible
        if (visible) {
            notifyItemInserted(comments.size)
        } else {
            notifyItemRemoved(comments.size)
        }
    }

    fun isLoadingFooterVisible(): Boolean = isLoadingFooterVisible

    inner class CommentViewHolder(private val commentItemView: CommentItemView) : RecyclerView.ViewHolder(commentItemView) {

        fun bind(comment: Comment) {
            // 调试信息：打印评论和回复数据
            android.util.Log.d("CommentAdapter", "绑定评论: ${comment.content}, 回复数量: ${comment.replies.size}")
            comment.replies.forEachIndexed { index, reply ->
                android.util.Log.d("CommentAdapter", "  回复$index: ${reply.content}")
            }
            
            ensureLocalReplies(comment)

            // 使用CommentItemView设置评论数据
            commentItemView.setCommentData(
                nickname = comment.user.nickname,
                content = comment.content,
                time = TimeFormatter.formatTime(comment.createdAt),
                location = comment.location, // 使用Comment模型中的location字段
                likeCount = comment.likeCount.toInt(), // 转换为Int类型
                isLiked = comment.isLiked,
                isSubComment = false, // 顶级评论
                replyTarget = null,
                replyCount = comment.replies.size,
                avatar = comment.user.avatar // 传入头像URL
            )

            // 设置点击监听器
            commentItemView.setOnLikeClickListener {
                // 先执行动画，然后调用回调
                commentItemView.animateLikeButton(!comment.isLiked)
                onLikeClick(comment)
            }

            commentItemView.setOnReplyClickListener {
                onReplyClick(comment)
            }

            commentItemView.setOnExpandClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    requestMoreReplies(comment, position)
                }
            }

            val state = replyDisplayStates.getOrPut(comment.commentId) { ReplyDisplayState() }

            // 初始化每条评论的默认可见回复数量：
            // - 如果总回复数 <= 3，则全部显示；
            // - 如果总回复数 > 3，则默认显示前 3 条，其余通过“展开更多”加载。
            if (state.displayedCount == 0 && comment.replies.isNotEmpty()) {
                state.displayedCount = if (comment.replies.size <= 3) {
                    comment.replies.size
                } else {
                    3
                }
            }

            val displayedReplies = if (state.displayedCount > 0) {
                comment.replies.take(state.displayedCount)
            } else {
                emptyList()
            }

            val replyAdapter = ReplyAdapter(displayedReplies, onLikeClick, onReplyClick)
            commentItemView.setReplyAdapter(replyAdapter)
            commentItemView.updateReplySection(
                totalReplies = comment.replies.size,
                visibleReplies = state.displayedCount,
                isLoading = state.isLoading
            )
        }

        private fun requestMoreReplies(comment: Comment, position: Int) {
            if (comment.replies.isEmpty()) {
                return
            }
            val state = replyDisplayStates.getOrPut(comment.commentId) { ReplyDisplayState() }
            if (state.isLoading || state.displayedCount >= comment.replies.size) {
                return
            }

            state.isLoading = true
            notifyItemChanged(position)

            ensureLocalReplies(comment)

            mainHandler.postDelayed({
                val newCount = (state.displayedCount + maxRepliesPerLoad).coerceAtMost(comment.replies.size)
                state.displayedCount = newCount
                state.isLoading = false
                notifyItemChanged(position)
            }, simulatedReplyLoadDelayMs)
        }


        private fun ensureLocalReplies(comment: Comment) {
            // 真实数据模式下，后端已经返回了回复列表
            // 不再使用模拟数据
            // 如果需要加载更多回复，应该通过API请求获取
        }
    }

    /**
     * 回复适配器
     */
    inner class ReplyAdapter(
        private val replies: List<Comment>,
        private val onLikeClick: (Comment) -> Unit,
        private val onReplyClick: (Comment) -> Unit
    ) : RecyclerView.Adapter<ReplyAdapter.ReplyViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReplyViewHolder {
            val commentItemView = CommentItemView(parent.context)
            return ReplyViewHolder(commentItemView)
        }

        override fun onBindViewHolder(holder: ReplyViewHolder, position: Int) {
            val reply = replies[position]
            holder.bind(reply)
        }

        override fun getItemCount(): Int = replies.size

        inner class ReplyViewHolder(private val commentItemView: CommentItemView) : RecyclerView.ViewHolder(commentItemView) {
            fun bind(reply: Comment) {
                // 设置子评论数据
                commentItemView.setCommentData(
                    nickname = reply.user.nickname,
                    content = reply.content,
                    time = TimeFormatter.formatTime(reply.createdAt),
                    location = reply.location, // 使用Comment模型中的location字段
                    likeCount = reply.likeCount.toInt(), // 转换为Int类型
                    isLiked = reply.isLiked,
                    isSubComment = true, // 标记为子评论
                    replyTarget = reply.replyToUser?.nickname,
                    replyCount = 0, // 子评论通常不显示回复数量
                    avatar = reply.user.avatar // 传入头像URL
                )

                // 设置点击监听器
                commentItemView.setOnLikeClickListener {
                    // 先执行动画，然后调用回调
                    commentItemView.animateLikeButton(!reply.isLiked)
                    onLikeClick(reply)
                }

                commentItemView.setOnReplyClickListener {
                    onReplyClick(reply)
                }
            }
        }
    }

    inner class LoadingViewHolder(view: View) : RecyclerView.ViewHolder(view)
    
    /**
     * 外部调用：将指定顶级评论的可见回复数量至少设置为 [minCount]，并刷新该条目。
     * 用于在添加回复后自动展开一次回复列表。
     */
    fun expandRepliesFor(commentId: Long, minCount: Int = 1) {
        val state = replyDisplayStates.getOrPut(commentId) { ReplyDisplayState() }
        val index = comments.indexOfFirst { it.commentId == commentId }
        if (index == -1) return
        val totalReplies = comments[index].replies.size
        val target = minOf(minCount, totalReplies)
        if (state.displayedCount >= target) {
            // 已经显示足够，不需要更新
            return
        }
        state.displayedCount = target
        notifyItemChanged(index)
    }
}