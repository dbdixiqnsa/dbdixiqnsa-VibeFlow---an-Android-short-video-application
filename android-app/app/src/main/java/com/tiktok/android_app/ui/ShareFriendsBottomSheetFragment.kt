package com.tiktok.android_app.ui

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.tiktok.android_app.R
import com.tiktok.android_app.adapter.ShareFriendAdapter
import com.tiktok.android_app.model.FriendItem
import com.tiktok.android_app.model.ShareFriendDto
import com.tiktok.android_app.model.ShareType
import com.tiktok.android_app.network.VideoItem
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.FriendApiService
import com.tiktok.android_app.network.ShareApiService
import com.tiktok.android_app.utils.BehaviorReporter
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.UnifiedToast
import kotlinx.coroutines.launch

/**
 * 好友列表底部弹窗（用于分享视频给好友）
 */
class ShareFriendsBottomSheetFragment : BottomSheetDialogFragment() {

    private var video: VideoItem? = null
    private var currentUserId: Long = 0
    private var onShareSuccessListener: ((FriendItem, Long) -> Unit)? = null

    private lateinit var rvFriends: RecyclerView
    private lateinit var etSearch: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var ivClose: ImageView

    private lateinit var friendAdapter: ShareFriendAdapter
    private var allFriends = mutableListOf<FriendItem>()
    private var filteredFriends = mutableListOf<FriendItem>()

    private val searchHandler = Handler(Looper.getMainLooper())
    private val searchRunnable = Runnable { }
    private var currentSearchKeyword = ""

    companion object {
        private const val TAG = "ShareFriendsSheet"
        private const val ARG_VIDEO_ID = "arg_video_id"
        private const val ARG_VIDEO_TITLE = "arg_video_title"
        private const val ARG_VIDEO_DESCRIPTION = "arg_video_description"
        private const val ARG_VIDEO_COVER = "arg_video_cover"
        private const val ARG_VIDEO_URL = "arg_video_url"
        private const val ARG_VIDEO_DURATION = "arg_video_duration"
        private const val ARG_VIDEO_VIEW_COUNT = "arg_video_view_count"
        private const val ARG_VIDEO_LIKE_COUNT = "arg_video_like_count"
        private const val SEARCH_DEBOUNCE_DELAY = 300L

        fun newInstance(video: VideoItem): ShareFriendsBottomSheetFragment {
            return ShareFriendsBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putLong(ARG_VIDEO_ID, video.videoId)
                    putString(ARG_VIDEO_TITLE, video.title ?: "")
                    putString(ARG_VIDEO_DESCRIPTION, video.description ?: "")
                    putString(ARG_VIDEO_COVER, video.cover ?: "")
                    putString(ARG_VIDEO_URL, video.videoUrl ?: "")
                    putLong(ARG_VIDEO_DURATION, video.duration)
                    putLong(ARG_VIDEO_VIEW_COUNT, video.viewCount)
                    putLong(ARG_VIDEO_LIKE_COUNT, video.likeCount)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let { bundle ->
            val videoId = bundle.getLong(ARG_VIDEO_ID, 0)
            val title = bundle.getString(ARG_VIDEO_TITLE, "")
            val description = bundle.getString(ARG_VIDEO_DESCRIPTION, "")
            val cover = bundle.getString(ARG_VIDEO_COVER, "")
            val videoUrl = bundle.getString(ARG_VIDEO_URL, "")
            val duration = bundle.getLong(ARG_VIDEO_DURATION, 0)
            val viewCount = bundle.getLong(ARG_VIDEO_VIEW_COUNT, 0)
            val likeCount = bundle.getLong(ARG_VIDEO_LIKE_COUNT, 0)
            if (videoId > 0) {
                video = VideoItem(
                    videoId = videoId,
                    title = title,
                    description = description,
                    cover = cover,
                    videoUrl = videoUrl,
                    duration = duration,
                    viewCount = viewCount,
                    likeCount = likeCount
                )
            }
        }

        // 获取当前用户ID
        val prefs = requireContext().getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
        currentUserId = prefs.getLong("user_id", 0)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.bottom_sheet_share_friends, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initViews(view)
        setupRecyclerView()
        setupSearch()
        loadFriends()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        searchHandler.removeCallbacksAndMessages(null)
    }

    private fun initViews(view: View) {
        rvFriends = view.findViewById(R.id.rvFriends)
        etSearch = view.findViewById(R.id.etSearch)
        progressBar = view.findViewById(R.id.progressBar)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        ivClose = view.findViewById(R.id.ivClose)

        ivClose.setOnClickListener {
            dismiss()
        }
    }

    private fun setupRecyclerView() {
        friendAdapter = ShareFriendAdapter { friend ->
            sendShareMessage(friend)
        }

        rvFriends.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = friendAdapter
        }
    }

    private fun setupSearch() {
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val keyword = s?.toString() ?: ""
                currentSearchKeyword = keyword
                // 移除之前的搜索任务
                searchHandler.removeCallbacksAndMessages(null)
                // 添加新的搜索任务，带防抖延迟
                searchHandler.postDelayed({
                    // 只有当搜索关键词与当前输入一致时才执行搜索
                    if (currentSearchKeyword == keyword) {
                        filterFriends(keyword)
                    }
                }, SEARCH_DEBOUNCE_DELAY)
            }
        })

        etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                // 立即执行搜索，移除防抖延迟
                searchHandler.removeCallbacksAndMessages(null)
                filterFriends(currentSearchKeyword)
                hideKeyboard()
                true
            } else {
                false
            }
        }
    }

    private fun filterFriends(keyword: String) {
        if (keyword.isBlank()) {
            filteredFriends = allFriends.toMutableList()
        } else {
            filteredFriends = allFriends.filter { friend ->
                friend.nickname?.contains(keyword, ignoreCase = true) == true ||
                friend.username.contains(keyword, ignoreCase = true)
            }.toMutableList()
        }
        friendAdapter.setFriends(filteredFriends)
        tvEmpty.visibility = if (filteredFriends.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun loadFriends() {
        progressBar.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // 使用新的分享好友API（单向关注+互关，排除黑名单，且聊天状态为CONFIRMED或MUTUAL）
                val shareApi = ApiClient.createService(ShareApiService::class.java)
                Log.d(TAG, "loadFriends: calling getShareableFriends for userId=$currentUserId")
                val response = shareApi.getShareableFriends(currentUserId)

                Log.d(TAG, "loadFriends: response code=${response.code()}, isSuccessful=${response.isSuccessful}")
                
                if (response.isSuccessful && response.body()?.data != null) {
                    val friendDtoList = response.body()!!.data!!
                    Log.d(TAG, "loadFriends: got ${friendDtoList.size} friends from API")
                    
                    allFriends = friendDtoList.map { dto ->
                        FriendItem(
                            userId = dto.userId,
                            username = dto.username,
                            nickname = dto.nickname,
                            avatar = dto.avatar,
                            followStatus = dto.relationType,
                            isMutual = dto.relationType == "mutual"
                        )
                    }.toMutableList()
                    filteredFriends = allFriends.toMutableList()
                    friendAdapter.setFriends(filteredFriends)

                    Log.d(TAG, "loadFriends: adapter set with ${filteredFriends.size} friends")
                    tvEmpty.visibility = if (allFriends.isEmpty()) View.VISIBLE else View.GONE
                } else {
                    Log.e(TAG, "Failed to load friends: ${response.code()}, body=${response.errorBody()?.string()}")
                    tvEmpty.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading friends", e)
                tvEmpty.visibility = View.VISIBLE
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun sendShareMessage(friend: FriendItem) {
        val videoItem = video ?: return

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // 1. 发送视频分享消息到聊天（通过WebSocket）
                sendVideoShareMessage(friend.userId, videoItem)

                // 2. 分享成功提示
                UnifiedToast.showCenter(
                    requireContext(),
                    "已发送给 ${friend.nickname ?: friend.username}",
                    ColorTheme.DARK_TRANSPARENT
                )

                // 分享成功后上报行为
                BehaviorReporter.reportShare(videoItem.videoId, ShareType.FRIEND.value)

                // 回调传递分享数
                onShareSuccessListener?.invoke(friend, videoItem.shareCount + 1)
                dismiss()
            } catch (e: Exception) {
                Log.e(TAG, "Error sending share message", e)
                UnifiedToast.showCenter(
                    requireContext(),
                    "发送失败，请重试",
                    ColorTheme.DARK_TRANSPARENT
                )
            }
        }
    }

    /**
     * 发送视频分享消息到聊天
     */
    private fun sendVideoShareMessage(receiverId: Long, videoItem: VideoItem) {
        try {
            // 构建视频分享消息的JSON内容
            val messageContent = buildString {
                append("{")
                append("\"videoId\":${videoItem.videoId},")
                append("\"videoUrl\":\"${videoItem.videoUrl ?: ""}\",")
                append("\"videoCover\":\"${videoItem.cover ?: ""}\",")
                append("\"likeCount\":${videoItem.likeCount},")
                append("\"duration\":${videoItem.duration},")
                append("\"title\":\"${videoItem.title ?: ""}\"")
                append("}")
            }

            // 生成客户端消息ID
            val clientMessageId = java.util.UUID.randomUUID().toString()

            // 通过WebSocket发送视频分享消息（messageType = 3 表示视频分享）
            com.tiktok.android_app.network.WebSocketProvider.sendMessage(
                receiverId,
                messageContent,
                3, // 视频分享消息类型
                clientMessageId
            )

            Log.d(TAG, "Video share message sent: videoId=${videoItem.videoId}, receiverId=$receiverId")
        } catch (e: Exception) {
            Log.e(TAG, "Error sending video share message", e)
        }
    }

    private fun hideKeyboard() {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etSearch.windowToken, 0)
    }

    fun setOnShareSuccessListener(listener: (FriendItem, Long) -> Unit) {
        onShareSuccessListener = listener
    }

    fun show(fragmentManager: FragmentManager) {
        show(fragmentManager, "ShareFriendsBottomSheet")
    }
}
