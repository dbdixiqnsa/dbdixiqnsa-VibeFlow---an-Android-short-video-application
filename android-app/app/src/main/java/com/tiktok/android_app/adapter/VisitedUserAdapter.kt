package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CircleCrop
import com.bumptech.glide.request.RequestOptions
import com.tiktok.android_app.R
import com.tiktok.android_app.network.VisitedUser

/**
 * 常访的人列表适配器
 */
class VisitedUserAdapter(
    private val users: MutableList<VisitedUser>,
    private val onItemClick: (VisitedUser) -> Unit
) : RecyclerView.Adapter<VisitedUserAdapter.ViewHolder>() {

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivAvatar: ImageView = itemView.findViewById(R.id.ivAvatar)
        val tvNickname: TextView = itemView.findViewById(R.id.tvNickname)
        val tvUsername: TextView = itemView.findViewById(R.id.tvUsername)
        val tvVisitCount: TextView = itemView.findViewById(R.id.tvVisitCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_visited_user, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val user = users[position]

        // 设置头像
        if (!user.avatar.isNullOrEmpty()) {
            Glide.with(holder.itemView.context)
                .load(user.avatar)
                .apply(RequestOptions().transform(CircleCrop()))
                .placeholder(R.drawable.ic_default_avatar)
                .error(R.drawable.ic_default_avatar)
                .into(holder.ivAvatar)
        } else {
            holder.ivAvatar.setImageResource(R.drawable.ic_default_avatar)
        }

        // 设置昵称
        holder.tvNickname.text = user.nickname ?: "用户${user.userId}"

        // 设置用户名
        holder.tvUsername.text = "@${user.username}"

        // 设置访问次数
        val visitText = when {
            user.visitCount >= 10000 -> "${user.visitCount / 10000}万次访问"
            user.visitCount >= 1000 -> String.format("%.1f千次访问", user.visitCount / 1000.0)
            else -> "${user.visitCount}次访问"
        }
        holder.tvVisitCount.text = visitText

        // 点击事件
        holder.itemView.setOnClickListener {
            onItemClick(user)
        }
    }

    override fun getItemCount(): Int = users.size

    fun setUsers(newUsers: List<VisitedUser>) {
        users.clear()
        users.addAll(newUsers)
        notifyDataSetChanged()
    }

    fun getUsers(): List<VisitedUser> = users
}
