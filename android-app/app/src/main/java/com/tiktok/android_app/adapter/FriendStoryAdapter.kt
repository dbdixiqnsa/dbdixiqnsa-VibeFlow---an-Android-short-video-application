package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.FriendStory
import com.tiktok.android_app.utils.ImageLoader
import com.tiktok.android_app.widget.CircleImageView

class FriendStoryAdapter(
    private val stories: List<FriendStory>
) : RecyclerView.Adapter<FriendStoryAdapter.StoryViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StoryViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_friend_story, parent, false)
        return StoryViewHolder(view)
    }

    override fun getItemCount(): Int = stories.size

    override fun onBindViewHolder(holder: StoryViewHolder, position: Int) {
        val story = stories[position]
        val context = holder.itemView.context
        holder.userName.text = if (story.isSelfStory) story.badgeText else story.user.nickname
        holder.badge.text = story.badgeText
        holder.badge.isVisible = !story.isSelfStory
        holder.storyRing.setBackgroundResource(
            if (story.isNew) R.drawable.bg_story_ring_new else R.drawable.bg_story_ring_muted
        )
        ImageLoader.loadCircleImageOptimized(context, story.user.avatar ?: "", holder.avatar)
    }

    class StoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val storyRing: View = itemView.findViewById(R.id.storyRing)
        val avatar: CircleImageView = itemView.findViewById(R.id.storyAvatar)
        val userName: TextView = itemView.findViewById(R.id.storyName)
        val badge: TextView = itemView.findViewById(R.id.storyBadge)
    }
}

