package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.FriendItem
import com.tiktok.android_app.utils.ImageLoader

/**
 * 好友列表适配器（用于分享给好友）
 */
class ShareFriendAdapter(
    private val onFriendClickListener: (FriendItem) -> Unit
) : RecyclerView.Adapter<ShareFriendAdapter.FriendViewHolder>() {

    private val friends = mutableListOf<FriendItem>()

    fun setFriends(newFriends: List<FriendItem>) {
        friends.clear()
        friends.addAll(newFriends)
        notifyDataSetChanged()
    }

    fun addFriends(newFriends: List<FriendItem>) {
        val startPosition = friends.size
        friends.addAll(newFriends)
        notifyItemRangeInserted(startPosition, newFriends.size)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FriendViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_share_friend, parent, false)
        return FriendViewHolder(view)
    }

    override fun onBindViewHolder(holder: FriendViewHolder, position: Int) {
        holder.bind(friends[position])
    }

    override fun getItemCount(): Int = friends.size

    inner class FriendViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivAvatar: ImageView = itemView.findViewById(R.id.ivAvatar)
        private val tvNickname: TextView = itemView.findViewById(R.id.tvNickname)
        private val tvUsername: TextView = itemView.findViewById(R.id.tvUsername)
        private val tvMutualTag: TextView = itemView.findViewById(R.id.tvMutualTag)
        private val tvSend: TextView = itemView.findViewById(R.id.tvSend)

        fun bind(friend: FriendItem) {
            // 设置头像
            if (!friend.avatar.isNullOrBlank()) {
                ImageLoader.loadCircleImageOptimized(itemView.context, friend.avatar, ivAvatar)
            } else {
                ivAvatar.setImageResource(R.drawable.ic_default_avatar)
            }

            // 设置昵称
            tvNickname.text = friend.nickname ?: friend.username

            // 设置用户名
            tvUsername.text = "@${friend.username}"

            // 显示互关标识
            tvMutualTag.visibility = if (friend.isMutual) View.VISIBLE else View.GONE

            // 点击发送
            tvSend.setOnClickListener {
                onFriendClickListener(friend)
            }

            // 整个item点击也触发发送
            itemView.setOnClickListener {
                onFriendClickListener(friend)
            }
        }
    }
}
