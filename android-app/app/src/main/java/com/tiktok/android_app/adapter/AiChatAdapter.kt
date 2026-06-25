package com.tiktok.android_app.adapter

import android.content.Context
import android.content.Intent
import android.text.Spannable
import android.text.SpannableString
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.tiktok.android_app.R
import com.tiktok.android_app.model.AiChatItem
import com.tiktok.android_app.model.AssistantChatItem
import com.tiktok.android_app.model.ProductCard
import com.tiktok.android_app.model.StoreCard
import com.tiktok.android_app.model.UserChatItem
import com.tiktok.android_app.ProductDetailActivity
import com.tiktok.android_app.utils.MarkdownSegment
import com.tiktok.android_app.utils.MarkdownTableParser
import io.noties.markwon.Markwon
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin

/**
 * AI聊天专用的 Adapter
 * 支持用户消息和AI助手消息（含商品卡片、商家卡片）
 */
class AiChatAdapter(
    private val items: MutableList<AiChatItem>,
    private val currentUserId: Long,
    private val avatarProvider: (Long) -> String? = { null },
    private val onAddToCart: ((ProductCard) -> Unit)? = null,
    private val onAddToCartComplete: ((ProductCard, Boolean) -> Unit)? = null
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val VIEW_TYPE_USER = 1
        private const val VIEW_TYPE_ASSISTANT = 2
    }

    // Markwon 实例缓存
    private var markwonCache: Markwon? = null
    private var cachedContext: android.content.Context? = null

    /**
     * 获取或创建 Markwon 实例
     */
    private fun getMarkwon(context: android.content.Context): Markwon {
        if (markwonCache == null || cachedContext != context) {
            markwonCache = Markwon.builder(context)
                .usePlugin(StrikethroughPlugin.create())
                .usePlugin(TablePlugin.create(context))
                .build()
            cachedContext = context
        }
        return markwonCache!!
    }

    /**
     * 渲染 Markdown 并处理标题大小
     */
    private fun renderMarkdownWithCustomHeading(textView: TextView, content: String) {
        val context = textView.context
        val baseTextSize = 24f // 基础字体大小 (sp)

        // 先用 Markwon 渲染 Markdown
        val markwon = getMarkwon(context)
        val spanned = markwon.toMarkdown(content)

        // 创建可编辑的副本
        val spannableString = SpannableString(spanned)

        // 查找并处理标题 span
        val spans = spannableString.getSpans(0, spannableString.length, Any::class.java)
        for (span in spans) {
            val spanClassName = span.javaClass.simpleName
            if (spanClassName.contains("Heading")) {
                val start = spannableString.getSpanStart(span)
                val end = spannableString.getSpanEnd(span)
                val flags = spannableString.getSpanFlags(span)

                // 根据标题级别设置稍大的倍数
                val sizeMultiplier = when {
                    spanClassName.contains("H1") -> 2.2f
                    spanClassName.contains("H2") -> 2.15f
                    spanClassName.contains("H3") -> 2.1f
                    else -> 2.05f
                }
                val headingSize = (baseTextSize * sizeMultiplier).toInt()

                spannableString.setSpan(
                    AbsoluteSizeSpan(headingSize, false),
                    start,
                    end,
                    flags
                )
            }
        }

        textView.text = spannableString
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is UserChatItem -> VIEW_TYPE_USER
            is AssistantChatItem -> VIEW_TYPE_ASSISTANT
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_USER -> {
                val view = inflater.inflate(R.layout.item_ai_chat_user, parent, false)
                UserMessageViewHolder(view)
            }
            VIEW_TYPE_ASSISTANT -> {
                val view = inflater.inflate(R.layout.item_ai_chat_assistant, parent, false)
                AssistantMessageViewHolder(view)
            }
            else -> throw IllegalArgumentException("Unknown view type: $viewType")
        }
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = items[position]
        when (holder) {
            is UserMessageViewHolder -> holder.bind(item as UserChatItem)
            is AssistantMessageViewHolder -> holder.bind(item as AssistantChatItem)
        }
    }

    /**
     * 用户消息 ViewHolder
     */
    inner class UserMessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvMessageText: TextView = itemView.findViewById(R.id.tvMessageText)
        private val ivAvatar: ImageView = itemView.findViewById(R.id.ivAvatar)

        fun bind(item: UserChatItem) {
            tvMessageText.text = item.content

            // 加载用户头像
            val avatarUrl = avatarProvider(currentUserId)
            if (!avatarUrl.isNullOrEmpty()) {
                Glide.with(itemView.context)
                    .load(avatarUrl)
                    .circleCrop()
                    .placeholder(R.drawable.default_user_photo)
                    .into(ivAvatar)
            } else {
                ivAvatar.setImageResource(R.drawable.default_user_photo)
            }
        }
    }

    /**
     * AI助手消息 ViewHolder
     */
    inner class AssistantMessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivAiAvatar: ImageView = itemView.findViewById(R.id.ivAiAvatar)
        private val ivAiLoading: ImageView = itemView.findViewById(R.id.ivAiLoading)
        private val contentContainer: LinearLayout = itemView.findViewById(R.id.contentContainer)
        private val layoutStoreCards: LinearLayout = itemView.findViewById(R.id.layoutStoreCards)
        private val rvStoreCards: RecyclerView = itemView.findViewById(R.id.rvStoreCards)
        private val layoutProductCards: LinearLayout = itemView.findViewById(R.id.layoutProductCards)
        private val rvProductCards: RecyclerView = itemView.findViewById(R.id.rvProductCards)

        private var productAdapter: ProductCardAdapter? = null
        private var storeAdapter: StoreCardAdapter? = null

        fun bind(item: AssistantChatItem) {
            // 显示AI头像
            Glide.with(itemView.context)
                .load(R.raw.ai_photo)
                .diskCacheStrategy(DiskCacheStrategy.NONE)
                .circleCrop()
                .into(ivAiAvatar)

            // 处理AI思考中状态（内容为空时显示loading）
            if (item.content.isEmpty()) {
                ivAiLoading.visibility = View.VISIBLE
                Glide.with(itemView.context)
                    .load(R.raw.loading)
                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                    .into(ivAiLoading)
                contentContainer.visibility = View.GONE
            } else {
                ivAiLoading.visibility = View.GONE
                contentContainer.visibility = View.VISIBLE

                // 按段落渲染：文本用 Markwon，表格用 TableLayout 单独样式
                val segments = MarkdownTableParser.parseToSegments(item.content)
                contentContainer.removeAllViews()
                val ctx = itemView.context
                for (segment in segments) {
                    when (segment) {
                        is MarkdownSegment.Text -> {
                            val tv = TextView(ctx).apply {
                                layoutParams = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                ).apply { bottomMargin = 12 }
                                setTextColor(ContextCompat.getColor(ctx, R.color.black))
                                textSize = 14f
                            }
                            renderMarkdownWithCustomHeading(tv, segment.content)
                            contentContainer.addView(tv)
                        }
                        is MarkdownSegment.Table -> {
                            // 创建水平滚动视图包装表格
                            val scrollView = android.widget.HorizontalScrollView(ctx).apply {
                                layoutParams = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT
                                ).apply { bottomMargin = 12 }
                                scrollBarStyle = android.widget.ScrollView.SCROLLBARS_OUTSIDE_INSET
                                isHorizontalScrollBarEnabled = false  // 隐藏水平滚动条
                            }
                            val tableLayout = MarkdownTableParser.createStyledTable(
                                ctx, segment.headers, segment.rows
                            )
                            scrollView.addView(tableLayout)
                            contentContainer.addView(scrollView)
                        }
                    }
                }
            }

            // 显示商家卡片
            if (item.stores.isNotEmpty()) {
                layoutStoreCards.visibility = View.VISIBLE
                if (storeAdapter == null) {
                    storeAdapter = StoreCardAdapter(item.stores) { storeCard ->
                        // 点击商家卡片 - 跳转到商家首页（暂未实现）
                    }
                    rvStoreCards.adapter = storeAdapter
                    rvStoreCards.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(
                        itemView.context,
                        RecyclerView.HORIZONTAL,
                        false
                    )
                } else {
                    storeAdapter?.updateData(item.stores)
                }
            } else {
                layoutStoreCards.visibility = View.GONE
            }

            // 显示商品卡片
            if (item.products.isNotEmpty()) {
                layoutProductCards.visibility = View.VISIBLE
                if (productAdapter == null) {
                    productAdapter = ProductCardAdapter(
                        products = item.products,
                        onAddToCart = { product -> onAddToCart?.invoke(product) },
                        onAddToCartComplete = { product, success -> onAddToCartComplete?.invoke(product, success) },
                        onViewDetail = { product ->
                            val intent = Intent(
                                itemView.context,
                                ProductDetailActivity::class.java
                            ).apply {
                                putExtra("productId", product.id)
                            }
                            itemView.context.startActivity(intent)
                        }
                    )
                    rvProductCards.adapter = productAdapter
                    rvProductCards.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(
                        itemView.context,
                        RecyclerView.HORIZONTAL,
                        false
                    )
                } else {
                    productAdapter?.updateData(item.products)
                }
            } else {
                layoutProductCards.visibility = View.GONE
            }
        }
    }
}
