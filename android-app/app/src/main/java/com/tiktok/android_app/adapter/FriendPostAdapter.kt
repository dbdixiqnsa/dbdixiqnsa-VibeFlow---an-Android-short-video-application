package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.FriendPost
import com.tiktok.android_app.utils.ImageLoader
import com.tiktok.android_app.utils.NumberFormatter
import com.tiktok.android_app.widget.CircleImageView

class FriendPostAdapter(
    private val posts: List<FriendPost>
) : RecyclerView.Adapter<FriendPostAdapter.PostViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PostViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_friend_post, parent, false)
        return PostViewHolder(view)
    }

    override fun getItemCount(): Int = posts.size

    override fun onBindViewHolder(holder: PostViewHolder, position: Int) {
        val post = posts[position]
        val context = holder.itemView.context
        ImageLoader.loadCircleImageOptimized(context, post.user.avatar ?: "", holder.avatar)
        holder.userName.text = post.user.nickname
        holder.userId.text = "@${post.user.username}"
        holder.tagLine.text = post.tagLine
        holder.description.text = post.description
        holder.metaInfo.text = "${post.location} · ${post.publishedTime}"
        holder.likeCount.text = formatCount(post.likeCount)
        holder.commentCount.text = formatCount(post.commentCount)
        ImageLoader.loadImage(context, post.mediaUrl, holder.cover)
    }

    private fun formatCount(count: Long): String {
        return NumberFormatter.formatCount(count)
    }

    class PostViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val avatar: CircleImageView = itemView.findViewById(R.id.postAvatar)
        val userName: TextView = itemView.findViewById(R.id.postUserName)
        val userId: TextView = itemView.findViewById(R.id.postUserId)
        val tagLine: TextView = itemView.findViewById(R.id.postTagLine)
        val description: TextView = itemView.findViewById(R.id.postDescription)
        val metaInfo: TextView = itemView.findViewById(R.id.postMeta)
        val cover: ImageView = itemView.findViewById(R.id.postCover)
        val likeCount: TextView = itemView.findViewById(R.id.postLikeCount)
        val commentCount: TextView = itemView.findViewById(R.id.postCommentCount)
    }
}

