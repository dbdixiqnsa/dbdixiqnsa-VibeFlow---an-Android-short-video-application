package com.tiktok.android_app.adapter

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.network.SearchUserInfo
import com.tiktok.android_app.utils.ImageLoader
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import java.util.regex.Pattern
import com.tiktok.android_app.utils.NumberFormatter


/**
 * 搜索用户列表适配器
 * 负责将 SearchUserInfo 渲染为列表项，并提供关注按钮点击回调
 */
class SearchUserAdapter(
    private val context: Context,
    private val items: MutableList<SearchUserInfo>,
    private val onFollowClick: (SearchUserInfo, Int) -> Unit,
    private val onItemClick: (SearchUserInfo) -> Unit
) : RecyclerView.Adapter<SearchUserAdapter.UserViewHolder>() {

    // 当前高亮关键字（不包含空白）
    private var keyword: String = ""

    fun setKeyword(k: String) {
        keyword = k.trim()
        notifyDataSetChanged()
    }

    private fun highlightText(original: String?, keyword: String): CharSequence {
        if (original.isNullOrBlank() || keyword.isBlank()) return original ?: ""
        try {
            val sb = SpannableStringBuilder(original)
            val pattern = Pattern.compile(Pattern.quote(keyword), Pattern.CASE_INSENSITIVE)
            val matcher = pattern.matcher(original)
            val color = context.resources.getColor(R.color.tiktok_pink)
            while (matcher.find()) {
                val start = matcher.start()
                val end = matcher.end()
                sb.setSpan(ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            return sb
        } catch (_: Exception) {
            return original
        }
    }

    inner class UserViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivAvatar: ImageView = view.findViewById(R.id.ivUserAvatar)
        val tvName: TextView = view.findViewById(R.id.tvUserName)
        val tvAccount: TextView = view.findViewById(R.id.tvUserAccount)
        val btnFollow: TextView = view.findViewById(R.id.btnFollow)
    }

    // 将 dp 转为 px（用于运行时调整宽度）
    private fun dpToPx(dp: Int): Int {
        val density = context.resources.displayMetrics.density
        return (dp * density + 0.5f).toInt()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): UserViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_search_user, parent, false)
        return UserViewHolder(view)
    }

    override fun onBindViewHolder(holder: UserViewHolder, position: Int) {
        val user = items[position]
        // 名称高亮：优先显示昵称，否则使用 username
        val displayName = user.nickname ?: user.username
        holder.tvName.text = highlightText(displayName, keyword)
        // 账号行组合文本：把 account 与 signature 合并为最多两行显示，超过使用 ellipsize 并配合渐变遮罩
        val followerText = NumberFormatter.formatCount(user.followerCount)
        val signature = user.signature ?: ""
        val accountLine = if (signature.isBlank()) {
            "抖音号:${user.username} 粉丝:${followerText}"
        } else {
            "抖音号:${user.username} 粉丝:${followerText}  ·  ${signature}"
        }
        holder.tvAccount.text = highlightText(accountLine, keyword)
        // 单独的 signature TextView 已被合并到 accountLine，布局中不存在单独视图

        // 加载圆形头像
        val avatarUrl = user.avatar ?: ""
        ImageLoader.loadCircleImageOptimized(context, avatarUrl, holder.ivAvatar)

        // 按钮样式：如果已关注则显示已关注（灰色），否则显示粉色“关注”
        if (user.isFollowed) {
            holder.btnFollow.text = "已关注"
            holder.btnFollow.setBackgroundResource(R.drawable.bg_follow_gray)
            holder.btnFollow.setTextColor(context.resources.getColor(android.R.color.white))
            // 已关注使用 wrap_content + 较小内边距，让按钮更紧凑且带圆角
            val params = holder.btnFollow.layoutParams as ViewGroup.MarginLayoutParams
            params.width = ViewGroup.LayoutParams.WRAP_CONTENT
            holder.btnFollow.layoutParams = params
            holder.btnFollow.setPadding(dpToPx(8), holder.btnFollow.paddingTop, dpToPx(8), holder.btnFollow.paddingBottom)
        } else {
            holder.btnFollow.text = "关注"
            holder.btnFollow.setBackgroundResource(R.drawable.bg_follow_pink)
            holder.btnFollow.setTextColor(context.resources.getColor(R.color.white))
            // 未关注时仍然使用 wrap_content 和默认内边距
            val params = holder.btnFollow.layoutParams as ViewGroup.MarginLayoutParams
            params.width = ViewGroup.LayoutParams.WRAP_CONTENT
            holder.btnFollow.layoutParams = params
        }

        holder.btnFollow.setOnClickListener {
            onFollowClick(user, position)
        }
        // 点击整行进入用户主页
        holder.itemView.setOnClickListener {
            onItemClick(user)
        }
    }

    override fun getItemCount(): Int = items.size

    fun appendData(newItems: List<SearchUserInfo>) {
        val start = items.size
        items.addAll(newItems)
        notifyItemRangeInserted(start, newItems.size)
    }

    fun clearAndSet(newItems: List<SearchUserInfo>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    /**
     * 更新指定位置的关注状态（由外部调用）
     */
    fun updateFollowStateAt(position: Int, isFollowed: Boolean) {
        if (position < 0 || position >= items.size) return
        val old = items[position]
        val updated = old.copy(isFollowed = isFollowed)
        items[position] = updated
        notifyItemChanged(position)
    }
}


