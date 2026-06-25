package com.tiktok.android_app.adapter

import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.AiChatSessionDto

/**
 * AI聊天历史记录列表适配器
 */
class AiHistoryAdapter(
    private val onSessionClick: (AiChatSessionDto) -> Unit,
    private val onSessionLongClick: (AiChatSessionDto, View) -> Unit,
    private val onDeleteClick: (AiChatSessionDto) -> Unit
) : ListAdapter<AiChatSessionDto, AiHistoryAdapter.ViewHolder>(SessionDiffCallback()) {

    companion object {
        private const val TAG = "AiHistoryAdapter"
    }

    // 记录当前长按的会话ID，用于控制删除按钮显示
    private var longPressedPosition: Int = -1
    // 标记是否刚刚发生了长按（防止长按后触发点击事件）
    private var isLongPressed: Boolean = false

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_ai_history_session, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val session = getItem(position)
        holder.bind(session, position == longPressedPosition)
    }

    fun clearLongPressState() {
        val previousPosition = longPressedPosition
        longPressedPosition = -1
        if (previousPosition >= 0) {
            notifyItemChanged(previousPosition)
        }
    }

    /**
     * 清除长按状态但触发点击回调（用于外部点击时）
     */
    fun clearLongPressStateAndClick(clickCallback: (AiChatSessionDto) -> Unit) {
        val position = longPressedPosition
        if (position >= 0 && position < itemCount) {
            clickCallback(getItem(position))
        }
        clearLongPressState()
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvTitle: TextView = itemView.findViewById(R.id.tv_session_title)
        private val tvTime: TextView = itemView.findViewById(R.id.tv_session_time)
        private val btnDelete: ImageView = itemView.findViewById(R.id.btn_delete_session)
        private val contentLayout: View = itemView.findViewById(R.id.history_item_content)

        fun bind(session: AiChatSessionDto, isCurrentLongPressed: Boolean) {
            tvTitle.text = session.title.ifEmpty { "新对话" }
            tvTime.text = formatTime(session.updatedAt)

            // 清除旧的监听器，防止重复绑定
            contentLayout.setOnClickListener(null)
            contentLayout.setOnLongClickListener(null)
            itemView.setOnClickListener(null)
            itemView.setOnLongClickListener(null)

            // 重置长按标志
            isLongPressed = false

            // 点击事件 - 如果刚发生了长按则不触发
            contentLayout.setOnClickListener {
                onSessionClick(session)
            }

            // 长按事件 - 显示删除按钮
            contentLayout.setOnLongClickListener {
                val adapterPosition = adapterPosition
                if (adapterPosition != RecyclerView.NO_POSITION) {
                    val previousPosition = longPressedPosition
                    longPressedPosition = adapterPosition
                    isLongPressed = true  // 标记发生了长按
                    if (previousPosition >= 0 && previousPosition != adapterPosition) {
                        notifyItemChanged(previousPosition)
                    }
                    notifyItemChanged(adapterPosition)
                    onSessionLongClick(session, itemView)
                }
                true
            }

            // 删除按钮
            btnDelete.visibility = if (isCurrentLongPressed) View.VISIBLE else View.GONE
            btnDelete.setOnClickListener {
                onDeleteClick(session)
            }
        }

        private fun formatTime(timeStr: String): String {
            return try {
                // 解析 ISO 8601 格式时间
                val inputFormat = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.getDefault())
                val outputFormat = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                val date = inputFormat.parse(timeStr.replace("Z", ""))
                date?.let { outputFormat.format(it) } ?: timeStr
            } catch (e: Exception) {
                timeStr
            }
        }
    }

    class SessionDiffCallback : DiffUtil.ItemCallback<AiChatSessionDto>() {
        override fun areItemsTheSame(oldItem: AiChatSessionDto, newItem: AiChatSessionDto): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: AiChatSessionDto, newItem: AiChatSessionDto): Boolean {
            return oldItem == newItem
        }
    }
}
