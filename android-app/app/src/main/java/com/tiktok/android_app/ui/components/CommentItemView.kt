package com.tiktok.android_app.ui.components

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.recyclerview.widget.LinearLayoutManager
import com.tiktok.android_app.R
import com.tiktok.android_app.utils.ImageLoader
import kotlin.math.roundToInt

/**
 * 统一的评论组件
 * 支持显示顶级评论和子评论，通过参数控制显示样式
 */
class CommentItemView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ConstraintLayout(context, attrs, defStyleAttr) {

    private var avatarImageView: ImageView
    private var nicknameTextView: TextView
    private var replyTextPrefix: TextView
    private var replyTargetTextView: TextView
    private var contentTextView: TextView
    private var expandTextView: TextView
    private var expandTextButton: TextView
    private var expandArrowImageView: ImageView
    private var expandMoreContainer: LinearLayout
    private var expandActionContainer: LinearLayout
    private var replyLoadingIndicator: ProgressBar
    private var timeTextView: TextView
    private var locationSeparatorTextView: TextView
    private var locationTextView: TextView
    private var replyTextView: TextView
    private var likeContainer: LinearLayout
    private var likeButton: ImageView
    private var likeCountTextView: TextView
    private var replyContainer: LinearLayout
    private var replyRecyclerView: androidx.recyclerview.widget.RecyclerView

    // 状态变量
    private var isTextExpanded = false
    private var replyCount = 0
    private var displayedReplyCount = 0 // 当前显示的回复数量
    private var maxDisplayedReplies = 5 // 每次最多显示5条回复

    // 点击监听器
    private var onLikeClickListener: (() -> Unit)? = null
    private var onReplyClickListener: (() -> Unit)? = null
    private var onExpandClickListener: (() -> Unit)? = null
    private var onExpandTextClickListener: (() -> Unit)? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.item_comment, this, true)
        
        // 初始化视图
        avatarImageView = findViewById(R.id.avatarImageView)
        nicknameTextView = findViewById(R.id.nicknameTextView)
        replyTextPrefix = findViewById(R.id.replyTextPrefix)
        replyTargetTextView = findViewById(R.id.replyTargetTextView)
        contentTextView = findViewById(R.id.contentTextView)
        expandTextButton = findViewById(R.id.expandTextButton)
        timeTextView = findViewById(R.id.timeTextView)
        locationSeparatorTextView = findViewById(R.id.locationSeparator)
        locationTextView = findViewById(R.id.locationTextView)
        replyTextView = findViewById(R.id.replyTextView)
        likeButton = findViewById(R.id.likeButton)
        likeCountTextView = findViewById(R.id.likeCountTextView)
        replyContainer = findViewById(R.id.replyContainer)
        replyRecyclerView = findViewById(R.id.replyRecyclerView)
        expandTextView = findViewById(R.id.toggleRepliesTextView)
        expandArrowImageView = findViewById(R.id.expandArrowImageView)
        expandMoreContainer = findViewById(R.id.expandMoreContainer)
        expandActionContainer = findViewById(R.id.expandActionContainer)
        replyLoadingIndicator = findViewById(R.id.replyLoadingIndicator)
        likeContainer = findViewById(R.id.likeContainer)
        // 隐藏评论点赞区域
        likeContainer.visibility = GONE

        // 设置点击监听器
        setupClickListeners()
    }

    /**
     * 设置点击监听器
     */
    private fun setupClickListeners() {
        likeButton.setOnClickListener {
            onLikeClickListener?.invoke()
        }
        
        // 设置整个点赞容器的点击监听器
        likeContainer.setOnClickListener {
            onLikeClickListener?.invoke()
        }
        
        replyTextView.setOnClickListener {
            onReplyClickListener?.invoke()
        }
        
        expandActionContainer.setOnClickListener {
            android.util.Log.d("CommentItemView", "点击展开更多按钮")
            onExpandClickListener?.invoke()
        }

        expandTextView.setOnClickListener {
            android.util.Log.d("CommentItemView", "点击展开更多文案")
            onExpandClickListener?.invoke()
        }
        
        expandTextButton.setOnClickListener {
            toggleTextExpansion()
            onExpandTextClickListener?.invoke()
        }
    }

    /**
     * 切换文本展开状态
     */
    private fun toggleTextExpansion() {
        isTextExpanded = !isTextExpanded
        updateTextExpansion()
    }

    /**
     * 更新文本展开状态
     */
    private fun updateTextExpansion() {
        if (isTextExpanded) {
            contentTextView.maxLines = Integer.MAX_VALUE
            expandTextButton.text = "收起"
        } else {
            contentTextView.maxLines = 3
            expandTextButton.text = "展开"
        }
    }

    /**
     * 列表外部控制回复区域的展示状态
     */
    fun updateReplySection(totalReplies: Int, visibleReplies: Int, isLoading: Boolean) {
        replyCount = totalReplies
        displayedReplyCount = visibleReplies

        val shouldShowReplySection = totalReplies > 0 || visibleReplies > 0 || isLoading
        replyContainer.visibility = if (shouldShowReplySection) VISIBLE else GONE

        when {
            totalReplies == 0 -> {
                expandMoreContainer.visibility = GONE
                replyLoadingIndicator.visibility = GONE
                expandActionContainer.visibility = GONE
            }
            isLoading -> {
                expandMoreContainer.visibility = VISIBLE
                replyLoadingIndicator.visibility = VISIBLE
                expandActionContainer.visibility = GONE
            }
            totalReplies > visibleReplies -> {
                expandMoreContainer.visibility = VISIBLE
                replyLoadingIndicator.visibility = GONE
                expandActionContainer.visibility = VISIBLE

                val remaining = totalReplies - visibleReplies
                expandTextView.text = buildExpandRepliesLabel(remaining)
                expandArrowImageView.setImageResource(R.drawable.ic_expand_down)
                expandActionContainer.isEnabled = true
                expandActionContainer.alpha = 1f
            }
            else -> {
                expandMoreContainer.visibility = GONE
                replyLoadingIndicator.visibility = GONE
                expandActionContainer.visibility = GONE
            }
        }
    }

    /**
     * 设置评论数据
     */
    fun setCommentData(
        nickname: String,
        content: String,
        time: String,
        location: String? = null,
        likeCount: Int = 0,
        isLiked: Boolean = false,
        isSubComment: Boolean = false,
        replyTarget: String? = null,
        replyCount: Int = 0,
        avatar: String? = null
    ) {
        // 设置基本信息
        nicknameTextView.text = nickname
        contentTextView.text = content

        // 设置头像
        if (!avatar.isNullOrBlank()) {
            ImageLoader.loadCircleImageOptimized(context, avatar, avatarImageView)
        } else {
            avatarImageView.setImageResource(R.drawable.ic_default_avatar)
        }

        // 设置时间
        timeTextView.text = time

        // 处理位置信息：如果有location，显示省份部分（第一个"·"之前的部分）
        val province = extractProvince(location)
        if (!province.isNullOrBlank()) {
            locationTextView.text = province
            locationTextView.visibility = VISIBLE
            locationSeparatorTextView.visibility = VISIBLE
        } else {
            locationTextView.visibility = GONE
            locationSeparatorTextView.visibility = GONE
        }
        
        // 设置点赞状态
        updateLikeButton(isLiked)
        likeCountTextView.text = formatLikeCount(likeCount)
        
        // 设置回复目标 - 现在显示在用户名旁边
        if (replyTarget != null && replyTarget.isNotEmpty()) {
            replyTextPrefix.visibility = VISIBLE
            replyTargetTextView.text = "@$replyTarget"
            replyTargetTextView.visibility = VISIBLE
        } else {
            replyTextPrefix.visibility = GONE
            replyTargetTextView.visibility = GONE
        }
        
        // 回复按钮只显示"回复"文字
        replyTextView.text = "回复"
        
        // 设置回复数量
        this.replyCount = replyCount
        this.displayedReplyCount = 0 // 重置显示的回复数量
        replyContainer.visibility = GONE
        expandMoreContainer.visibility = GONE
        replyLoadingIndicator.visibility = GONE
        expandActionContainer.visibility = GONE
        
        android.util.Log.d("CommentItemView", "setCommentData: nickname=$nickname, replyCount=$replyCount")
        
        // 检查是否需要显示文本展开按钮
        checkTextExpansion()
        
        // 根据是否为子评论调整样式
        if (isSubComment) {
            applySubCommentStyle()
        } else {
            applyTopCommentStyle()
        }
    }

    /**
     * 检查是否需要显示文本展开按钮
     */
    private fun checkTextExpansion() {
        contentTextView.post {
            val lineCount = contentTextView.lineCount
            if (lineCount > 3) {
                expandTextButton.visibility = VISIBLE
                contentTextView.maxLines = 3
            } else {
                expandTextButton.visibility = GONE
                contentTextView.maxLines = Integer.MAX_VALUE
            }
        }
    }

    /**
     * 应用顶级评论样式
     */
    private fun applyTopCommentStyle() {
        // 头像大小
        avatarImageView.layoutParams = avatarImageView.layoutParams.apply {
            width = 32.dp()
            height = 32.dp()
        }
        
        // 字体大小
        nicknameTextView.textSize = 14f
        contentTextView.textSize = 14f
        timeTextView.textSize = 12f
        // locationTextView.textSize = 12f // 暂时注释掉
        replyTextView.textSize = 12f
        
        // 点赞按钮大小
        likeButton.layoutParams = likeButton.layoutParams.apply {
            width = 24.dp()
            height = 24.dp()
        }
        likeCountTextView.textSize = 12f
        likeContainer.minimumWidth = 40.dp()
        
        // 左边距
        val layoutParams = avatarImageView.layoutParams as ViewGroup.MarginLayoutParams
        layoutParams.leftMargin = 0
        avatarImageView.layoutParams = layoutParams
    }

    /**
     * 应用子评论样式
     */
    private fun applySubCommentStyle() {
        // 头像大小
        avatarImageView.layoutParams = avatarImageView.layoutParams.apply {
            width = 20.dp()
            height = 20.dp()
        }
        
        // 字体大小
        nicknameTextView.textSize = 13f
        contentTextView.textSize = 13f
        timeTextView.textSize = 11f
        // locationTextView.textSize = 11f // 暂时注释掉
        replyTextView.textSize = 11f
        
        // 点赞按钮大小
        likeButton.layoutParams = likeButton.layoutParams.apply {
            width = 22.dp()
            height = 22.dp()
        }
        likeCountTextView.textSize = 11f
        likeContainer.minimumWidth = 36.dp()
        
        // 左边距 - 子评论使用8dp左边距，更靠近主评论
        val layoutParams = avatarImageView.layoutParams as ViewGroup.MarginLayoutParams
        layoutParams.leftMargin = 8.dp()
        avatarImageView.layoutParams = layoutParams
    }

    /**
     * 更新点赞按钮状态
     */
    private fun updateLikeButton(isLiked: Boolean) {
        if (isLiked) {
            likeButton.setImageResource(R.drawable.ic_comment_like_filled)
            likeButton.clearColorFilter() // 清除颜色滤镜，使用图标本身的红色
        } else {
            likeButton.setImageResource(R.drawable.ic_comment_like_outline)
            likeButton.clearColorFilter() // 清除颜色滤镜，使用图标本身的灰色边框
        }
    }

    private fun Int.dp(): Int {
        return (this * resources.displayMetrics.density).roundToInt()
    }
    
    /**
     * 执行点赞动画
     */
    fun animateLikeButton(isLiked: Boolean) {
        // 确保不发生缩放
        likeButton.animate().cancel()
        likeButton.scaleX = 1f
        likeButton.scaleY = 1f
        
        // 仅通过透明度实现填充过渡
        val alphaAnimator = android.animation.ObjectAnimator.ofFloat(likeButton, "alpha", 0.4f, 1f)
        alphaAnimator.duration = 180
        alphaAnimator.interpolator = android.view.animation.DecelerateInterpolator()
        alphaAnimator.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationStart(animation: android.animation.Animator) {
                updateLikeButton(isLiked)
            }
        })
        alphaAnimator.start()
    }

    /**
     * 格式化点赞数
     */
    private fun formatLikeCount(count: Int): String {
        return when {
            count >= 1000000 -> "100万+"
            count >= 10000 -> {
                val wan = count / 10000
                val remainder = count % 10000
                if (remainder >= 1000) {
                    "${wan}.${remainder / 1000}万"
                } else {
                    "${wan}万"
                }
            }
            else -> count.toString()
        }
    }

    /**
     * 设置点赞点击监听器
     */
    fun setOnLikeClickListener(listener: () -> Unit) {
        onLikeClickListener = listener
    }

    /**
     * 设置回复点击监听器
     */
    fun setOnReplyClickListener(listener: () -> Unit) {
        onReplyClickListener = listener
    }

    /**
     * 设置展开点击监听器
     */
    fun setOnExpandClickListener(listener: () -> Unit) {
        onExpandClickListener = listener
    }

    /**
     * 设置文本展开点击监听器
     */
    fun setOnExpandTextClickListener(listener: () -> Unit) {
        onExpandTextClickListener = listener
    }

    private fun buildExpandRepliesLabel(remaining: Int): String {
        if (remaining < maxDisplayedReplies) {
            return "——  展开更多 ⌵"
        }
        val countText = if (remaining > 9999) {
            "9999+"
        } else {
            remaining.toString()
        }
        return "——  展开${countText}条回复 ⌵"
    }

    /**
     * 设置回复列表适配器
     */
    fun setReplyAdapter(adapter: androidx.recyclerview.widget.RecyclerView.Adapter<*>) {
        android.util.Log.d("CommentItemView", "设置回复适配器，适配器项目数: ${adapter.itemCount}")
        if (replyRecyclerView.layoutManager == null) {
            replyRecyclerView.layoutManager = LinearLayoutManager(context)
        }
        replyRecyclerView.adapter = adapter
    }

    /**
     * 从location中提取省份名称
     * location格式示例："广东·茂名·电白区"，返回第一个"·"之前的部分："广东"
     * 如果没有"·"或为空，则返回null
     * 注意：去掉省份名中的"省"或"自治区"或"市"等后缀
     */
    private fun extractProvince(location: String?): String? {
        if (location.isNullOrBlank()) {
            return null
        }
        val province = location.split("·").firstOrNull() ?: return null
        var result = province
        
        // 去掉后缀：自治区 > 省 > 市
        if (province.endsWith("自治区")) {
            result = province.replace("自治区", "")
        } else if (province.endsWith("省")) {
            result = province.replace("省", "")
        } else if (province.endsWith("市")) {
            // 直辖市也去掉"市"后缀
            result = province.replace("市", "")
        }
        
        return if (result.isBlank()) null else result
    }

}