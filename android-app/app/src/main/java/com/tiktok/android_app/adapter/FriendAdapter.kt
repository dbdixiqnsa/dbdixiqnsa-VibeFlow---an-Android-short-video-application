package com.tiktok.android_app.adapter

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.SectionIndexer
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.network.FriendDto
import com.tiktok.android_app.utils.ImageLoader
import java.util.Collections

/**
 * 好友列表适配器
 * 支持按拼音首字母排序和右侧快速滚动
 */
class FriendAdapter(
    private val context: Context,
    private val items: MutableList<FriendDto>,
    private val onItemClick: (FriendDto) -> Unit
) : RecyclerView.Adapter<FriendAdapter.FriendViewHolder>(), SectionIndexer {

    // 字母索引相关
    var sectionData: Array<String> = emptyArray()
    var sectionPositions: IntArray = intArrayOf()

    // 当前搜索关键字
    private var keyword: String = ""

    init {
        buildSections()
    }

    fun setKeyword(k: String) {
        keyword = k.trim().lowercase()
        notifyDataSetChanged()
    }

    private fun buildSections() {
        if (items.isEmpty()) {
            sectionData = emptyArray()
            sectionPositions = intArrayOf()
            return
        }

        val sectionMap = linkedMapOf<String, Int>()

        items.forEachIndexed { index, friend ->
            val displayName = friend.nickname ?: friend.username
            val firstLetter = getPinyinFirstLetter(displayName).uppercase()
            val section = if (firstLetter in "A".."Z") firstLetter else "#"

            if (!sectionMap.containsKey(section)) {
                sectionMap[section] = index
            }
        }

        sectionData = sectionMap.keys.toTypedArray()
        sectionPositions = sectionMap.values.toIntArray()
    }

    private fun getPinyinFirstLetter(str: String): String {
        if (str.isEmpty()) return "#"
        val firstChar = str[0]
        // 如果是英文字母，直接返回
        if (firstChar in 'a'..'z' || firstChar in 'A'..'Z') {
            return firstChar.uppercase()
        }
        // 如果是数字
        if (firstChar in '0'..'9') {
            return "#"
        }
        // 中文转拼音（简单实现）
        return chineseToPinyin(firstChar)
    }

    private fun chineseToPinyin(char: Char): String {
        val pinyinMap = mapOf(
            '阿' to "A", '啊' to "A", '爱' to "A",
            '八' to "B", '把' to "B", '白' to "B", '百' to "B", '本' to "B",
            '擦' to "C", '菜' to "C", '草' to "C",
            '大' to "D", '的' to "D", '得' to "D",
            '二' to "E",
            '发' to "F", '飞' to "F",
            '个' to "G", '工' to "G",
            '好' to "H", '和' to "H", '很' to "H",
            '一' to "Y", '以' to "Y", '意' to "Y",
            '我' to "W", '无' to "W", '五' to "W",
            '你' to "N", '那' to "N", '能' to "N",
            '他' to "T", '她' to "T", '它' to "T", '天' to "T", '同' to "T",
            '人' to "R", '如' to "R",
            '是' to "S", '说' to "S", '三' to "S",
            '在' to "Z", '中' to "Z", '正' to "Z", '着' to "Z"
        )
        return pinyinMap[char] ?: "#"
    }

    inner class FriendViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivAvatar: ImageView = view.findViewById(R.id.ivUserAvatar)
        val tvName: TextView = view.findViewById(R.id.tvUserName)
        val tvAccount: TextView = view.findViewById(R.id.tvUserAccount)
        val tvMutualTag: TextView = view.findViewById(R.id.tvMutualTag)
        val tvBlockedTag: TextView = view.findViewById(R.id.tvBlockedTag)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FriendViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_friend, parent, false)
        return FriendViewHolder(view)
    }

    override fun onBindViewHolder(holder: FriendViewHolder, position: Int) {
        val friend = items[position]

        // 显示名称
        holder.tvName.text = friend.nickname ?: friend.username

        // 显示抖音号
        holder.tvAccount.text = "抖音号:${friend.username}"

        // 加载头像
        ImageLoader.loadCircleImageOptimized(context, friend.avatar ?: "", holder.ivAvatar)

        // 互关标识
        holder.tvMutualTag.visibility = if (friend.isMutual) View.VISIBLE else View.GONE

        // 拉黑标识
        holder.tvBlockedTag.visibility = if (friend.isBlocked) View.VISIBLE else View.GONE

        // 点击进入用户主页
        holder.itemView.setOnClickListener {
            onItemClick(friend)
        }
    }

    override fun getItemCount(): Int = items.size

    fun clearAndSet(newItems: List<FriendDto>) {
        items.clear()
        items.addAll(newItems)
        buildSections()
        notifyDataSetChanged()
    }

    // SectionIndexer 实现
    override fun getSections(): Array<String> = sectionData

    override fun getPositionForSection(sectionIndex: Int): Int {
        if (sectionIndex < 0 || sectionIndex >= sectionPositions.size) {
            return 0
        }
        return sectionPositions[sectionIndex]
    }

    override fun getSectionForPosition(position: Int): Int {
        if (position < 0 || position >= items.size) {
            return 0
        }
        // 查找当前 position 对应的 section
        for (i in sectionPositions.indices.reversed()) {
            if (position >= sectionPositions[i]) {
                return i
            }
        }
        return 0
    }
}
