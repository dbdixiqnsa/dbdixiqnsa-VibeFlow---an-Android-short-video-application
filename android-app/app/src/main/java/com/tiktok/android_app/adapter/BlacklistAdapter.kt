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
 * 黑名单列表适配器
 * 负责将黑名单用户渲染为列表项，并提供解除拉黑按钮点击回调
 */
class BlacklistAdapter(
    private val context: Context,
    private val items: MutableList<SearchUserInfo>,
    private val onUnblockClick: (SearchUserInfo, Int) -> Unit,
    private val onItemClick: (SearchUserInfo) -> Unit
) : RecyclerView.Adapter<BlacklistAdapter.BlacklistViewHolder>() {

    // 当前高亮关键字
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

    inner class BlacklistViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivAvatar: ImageView = view.findViewById(R.id.ivUserAvatar)
        val tvName: TextView = view.findViewById(R.id.tvUserName)
        val tvAccount: TextView = view.findViewById(R.id.tvUserAccount)
        val btnUnblock: TextView = view.findViewById(R.id.btnUnblock)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BlacklistViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_blacklist_user, parent, false)
        return BlacklistViewHolder(view)
    }

    override fun onBindViewHolder(holder: BlacklistViewHolder, position: Int) {
        val user = items[position]
        // 名称高亮
        val displayName = user.nickname ?: user.username
        holder.tvName.text = highlightText(displayName, keyword)

        // 账号行
        val followerText = NumberFormatter.formatCount(user.followerCount)
        val signature = user.signature ?: ""
        val accountLine = if (signature.isBlank()) {
            "抖音号:${user.username} 粉丝:${followerText}"
        } else {
            "抖音号:${user.username} 粉丝:${followerText}  ·  ${signature}"
        }
        holder.tvAccount.text = highlightText(accountLine, keyword)

        // 加载圆形头像
        val avatarUrl = user.avatar ?: ""
        ImageLoader.loadCircleImageOptimized(context, avatarUrl, holder.ivAvatar)

        // 解除拉黑按钮点击
        holder.btnUnblock.setOnClickListener {
            onUnblockClick(user, position)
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

    fun removeAt(position: Int) {
        if (position >= 0 && position < items.size) {
            items.removeAt(position)
            notifyItemRemoved(position)
            notifyItemRangeChanged(position, items.size)
        }
    }
}
