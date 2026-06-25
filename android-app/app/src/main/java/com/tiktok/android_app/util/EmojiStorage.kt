package com.tiktok.android_app.util

import android.content.Context

class EmojiStorage(context: Context) {
    private val sharedPreferences = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun loadRecentEmojis(): List<String> {
        val stored = sharedPreferences.getString(KEY_RECENT_EMOJIS, "") ?: ""
        if (stored.isEmpty()) {
            return emptyList()
        }
        return stored.split(SEPARATOR).filter { it.isNotBlank() }
    }

    fun recordEmojiUsage(emoji: String) {
        if (emoji.isBlank()) return
        val recent = loadRecentEmojis().toMutableList()
        recent.remove(emoji)
        recent.add(0, emoji)
        if (recent.size > MAX_RECENT_EMOJIS) {
            recent.subList(MAX_RECENT_EMOJIS, recent.size).clear()
        }
        sharedPreferences.edit()
            .putString(KEY_RECENT_EMOJIS, recent.joinToString(SEPARATOR))
            .apply()
    }

    companion object {
        private const val PREF_NAME = "comment_emoji_storage"
        private const val KEY_RECENT_EMOJIS = "recent_emojis"
        private const val SEPARATOR = ","
        const val MAX_RECENT_EMOJIS = 8
    }
}

