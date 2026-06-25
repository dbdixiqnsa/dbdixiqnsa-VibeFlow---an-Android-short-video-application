package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R

class EmojiPickerAdapter(
    private val onEmojiSelected: (String) -> Unit
) : RecyclerView.Adapter<EmojiPickerAdapter.EmojiViewHolder>() {

    private val emojiList = mutableListOf<String>()

    fun submitList(emojis: List<String>) {
        emojiList.clear()
        emojiList.addAll(emojis)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EmojiViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_emoji_picker, parent, false)
        return EmojiViewHolder(view)
    }

    override fun onBindViewHolder(holder: EmojiViewHolder, position: Int) {
        holder.bind(emojiList[position])
    }

    override fun getItemCount(): Int = emojiList.size

    inner class EmojiViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val emojiText: TextView = itemView.findViewById(R.id.emojiTextView)

        fun bind(emoji: String) {
            emojiText.text = emoji
            itemView.setOnClickListener { onEmojiSelected(emoji) }
        }
    }
}

class RecentEmojiAdapter(
    private val onEmojiSelected: (String) -> Unit
) : RecyclerView.Adapter<RecentEmojiAdapter.RecentEmojiViewHolder>() {

    private val recentEmojis = mutableListOf<String>()

    fun submitList(emojis: List<String>) {
        recentEmojis.clear()
        recentEmojis.addAll(emojis)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecentEmojiViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_recent_emoji, parent, false)
        return RecentEmojiViewHolder(view)
    }

    override fun onBindViewHolder(holder: RecentEmojiViewHolder, position: Int) {
        holder.bind(recentEmojis[position])
    }

    override fun getItemCount(): Int = recentEmojis.size

    inner class RecentEmojiViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val emojiText: TextView = itemView.findViewById(R.id.emojiTextView)

        fun bind(emoji: String) {
            emojiText.text = emoji
            itemView.setOnClickListener { onEmojiSelected(emoji) }
        }
    }
}

