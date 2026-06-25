package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.content.Intent
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.tiktok.android_app.R
import com.tiktok.android_app.model.MessageThread
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import com.tiktok.android_app.utils.ImageLoader
import com.tiktok.android_app.widget.CircleImageView

class MessageThreadAdapter(
    private var threads: List<MessageThread>
) : RecyclerView.Adapter<MessageThreadAdapter.MessageViewHolder>() {

    private val gson = Gson()

    /**
     * 更新消息线程列表
     */
    fun updateThreads(newThreads: List<MessageThread>) {
        this.threads = newThreads
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_message_thread, parent, false)
        return MessageViewHolder(view)
    }

    override fun getItemCount(): Int = threads.size

    override fun onBindViewHolder(holder: MessageViewHolder, position: Int) {
        val thread = threads[position]
        val context = holder.itemView.context

        // 处理互动消息卡片（固定在列表顶部）
        if (thread.threadId == -2L) {
            // 互动消息样式：与普通用户条目同级，使用 SVG drawable
            holder.avatar.isVisible = true
            holder.avatar.setImageResource(R.drawable.ic_interactive_message)
            holder.userName.text = "互动消息"
            holder.lastMessage.text = "没有新通知"
            holder.time.text = ""
            holder.unreadBadge.isVisible = false
            holder.tagView.isVisible = false
            holder.muteIcon.isVisible = false
            return
        }

        // 处理空状态
        if (thread.chatStatus == "EMPTY") {
            // 空状态：隐藏头像，显示提示信息
            holder.avatar.isVisible = false
            holder.userName.text = "暂无消息"
            holder.lastMessage.text = thread.lastMessage
            holder.time.text = ""
            holder.unreadBadge.isVisible = false
            holder.tagView.isVisible = false
            holder.muteIcon.isVisible = false
            return
        }

        // 正常状态
        holder.avatar.isVisible = true
        ImageLoader.loadCircleImageOptimized(context, thread.user.avatar ?: "", holder.avatar)
        holder.userName.text = thread.user.nickname
        // 解析最后一条消息，如果是视频分享则显示message字段
        holder.lastMessage.text = parseLastMessage(thread.lastMessage)
        // 格式化线程时间：如果在5分钟内显示“刚刚”，否则按当天/一周/更早规则显示
        try {
            val formatted = formatThreadTime(thread.timestamp)
            holder.time.text = formatted
        } catch (_: Exception) {
            holder.time.text = thread.timestamp
        }
        // 显示未读数量或聊天状态
        when (thread.chatStatus) {
            "PENDING" -> {
                // 显示"待确认"标签（接收者视角）
                holder.unreadBadge.isVisible = true
                holder.unreadBadge.text = "待确认"
                holder.unreadBadge.setBackgroundResource(R.drawable.bg_pending_badge)
            }
            "WAITING" -> {
                // 等待确认状态：显示未读数量，不显示等待确认标签
                holder.unreadBadge.isVisible = thread.unreadCount > 0
                holder.unreadBadge.text = if (thread.unreadCount > 99) "99+" else thread.unreadCount.toString()
                holder.unreadBadge.setBackgroundResource(R.drawable.bg_unread_badge)
            }
            "CONFIRMED" -> {
                // 已确认状态：显示未读数量，不显示等待确认标签
                holder.unreadBadge.isVisible = thread.unreadCount > 0
                holder.unreadBadge.text = if (thread.unreadCount > 99) "99+" else thread.unreadCount.toString()
                holder.unreadBadge.setBackgroundResource(R.drawable.bg_unread_badge)
            }
            "REJECTED" -> {
                // 被拒绝状态：只有拒绝发起者才显示"已拒绝"标签，被拒绝者不显示红点
                if (thread.isRejectInitiator) {
                    holder.unreadBadge.isVisible = true
                    holder.unreadBadge.text = "已拒绝"
                    holder.unreadBadge.setBackgroundResource(R.drawable.bg_rejected_badge)
                } else {
                    // 被拒绝者：不显示任何红点
                    holder.unreadBadge.isVisible = false
                }
            }
            "BLOCKED" -> {
                // 被拉黑状态：只有拉黑发起者才显示拉黑标签，被拉黑者不显示红点
                if (thread.isBlockInitiator) {
                    holder.unreadBadge.isVisible = true
                    holder.unreadBadge.text = ""
                    holder.unreadBadge.setBackgroundResource(R.drawable.bg_blocked_badge)
                } else {
                    // 被拉黑者：不显示任何红点
                    holder.unreadBadge.isVisible = false
                }
            }
            else -> {
                // 显示未读数量
                holder.unreadBadge.isVisible = thread.unreadCount > 0
                holder.unreadBadge.text = if (thread.unreadCount > 99) "99+" else thread.unreadCount.toString()
                holder.unreadBadge.setBackgroundResource(R.drawable.bg_unread_badge)
            }
        }


        // 显示聊天状态或关系标签
        val statusText = when (thread.chatStatus) {
            "PENDING" -> "等待确认"
            "WAITING" -> "等待确认"  // 保留用户名称后面的待确认样式
            "CONFIRMED" -> ""  // 已确认不显示状态标签
            "REJECTED" -> if (thread.isRejectInitiator) "您已拒绝聊天" else "对方已拒绝聊天"
            "BLOCKED" -> if (thread.isBlockInitiator) "已拉黑对方" else "您已被拉黑"
            "MUTUAL" -> "互关"
            else -> thread.tag ?: ""
        }
        holder.tagView.isVisible = statusText.isNotBlank()
        holder.tagView.text = statusText
        holder.muteIcon.isVisible = thread.isMuted
        
        // 点击打开聊天页面，传递对方用户ID与昵称以及当前聊天状态
        holder.itemView.setOnClickListener {
            try {
                val intent = Intent(context, com.tiktok.android_app.ChatActivity::class.java)
                intent.putExtra("otherUserId", thread.user.userId)
                intent.putExtra("otherUserName", thread.user.nickname)
                intent.putExtra("otherUserAvatar", thread.user.avatar ?: "")
                intent.putExtra("chatStatus", thread.chatStatus)
                intent.putExtra("isRejectInitiator", thread.isRejectInitiator)
                intent.putExtra("isBlockInitiator", thread.isBlockInitiator)
                context.startActivity(intent)
            } catch (e: Exception) {
                android.util.Log.e("MessageThreadAdapter", "跳转聊天页面失败", e)
            }
        }

        // 消息页面不处理按钮事件，按钮事件只在聊天页面处理
    }


    class MessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val avatar: CircleImageView = itemView.findViewById(R.id.messageAvatar)
        val userName: TextView = itemView.findViewById(R.id.messageUserName)
        val lastMessage: TextView = itemView.findViewById(R.id.messageSnippet)
        val time: TextView = itemView.findViewById(R.id.messageTime)
        val unreadBadge: TextView = itemView.findViewById(R.id.messageUnreadBadge)
        val muteIcon: ImageView = itemView.findViewById(R.id.messageMuteIcon)
        val tagView: TextView = itemView.findViewById(R.id.messageTag)
    }

    // Helper: 格式化消息线程时间（支持多种时间格式）
    private fun formatThreadTime(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        val millis = parseIsoToMillis(iso) ?: return iso
        val now = System.currentTimeMillis()
        val diff = now - millis
        if (diff <= TimeUnit.MINUTES.toMillis(5)) return "刚刚"

        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val nowCal = Calendar.getInstance()
        val sdfTime = SimpleDateFormat("HH:mm", Locale.getDefault())
        val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        // 同一天
        if (cal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)) {
            return sdfTime.format(Date(millis))
        }

        // 一周以内
        val weekAgo = now - TimeUnit.DAYS.toMillis(7)
        if (millis >= weekAgo) {
            val weekdayNames = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")
            val weekday = weekdayNames[cal.get(Calendar.DAY_OF_WEEK) - 1]
            return "$weekday ${sdfTime.format(Date(millis))}"
        }

        // 更早
        return "${sdfDate.format(Date(millis))} ${sdfTime.format(Date(millis))}"
    }

    // Helper: 解析多种 ISO 日期格式为毫秒
    private fun parseIsoToMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss.SSS",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (p in patterns) {
            try {
                val sdf = SimpleDateFormat(p, Locale.getDefault())
                if (p.endsWith("'Z'")) sdf.timeZone = TimeZone.getTimeZone("UTC")
                val dt = sdf.parse(iso)
                if (dt != null) return dt.time
            } catch (_: Exception) {}
        }
        return null
    }

    /**
     * 解析最后一条消息，如果是视频分享类型则提取message字段
     */
    private fun parseLastMessage(lastMessage: String?): String {
        if (lastMessage.isNullOrBlank()) return ""

        // 尝试解析JSON
        return try {
            val jsonContent = gson.fromJson(lastMessage, JsonObject::class.java)
            if (jsonContent != null && jsonContent.has("message")) {
                // 如果有message字段，说明是视频分享类型的消息
                jsonContent.get("message")?.asString ?: lastMessage
            } else {
                // 普通文本消息直接返回
                lastMessage
            }
        } catch (e: Exception) {
            // 解析失败，返回原始内容
            lastMessage
        }
    }
}

