package com.tiktok.android_app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.tiktok.android_app.R
import com.tiktok.android_app.model.ShareRequest
import com.tiktok.android_app.model.ShareType
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.ShareApiService
import com.tiktok.android_app.network.VideoItem
import com.tiktok.android_app.utils.BehaviorReporter
import com.tiktok.android_app.utils.UnifiedToast
import kotlinx.coroutines.launch

/**
 * 分享类型选择底部弹窗
 */
class ShareBottomSheetFragment : BottomSheetDialogFragment() {

    private var video: VideoItem? = null
    private var onShareToFriendListener: ((VideoItem) -> Unit)? = null
    private var onShareLinkListener: ((VideoItem, Long) -> Unit)? = null
    private var onSharePlatformListener: ((VideoItem, Long) -> Unit)? = null

    companion object {
        private const val ARG_VIDEO_ID = "arg_video_id"
        private const val ARG_VIDEO_TITLE = "arg_video_title"
        private const val ARG_VIDEO_DESCRIPTION = "arg_video_description"
        private const val ARG_VIDEO_COVER = "arg_video_cover"
        private const val ARG_VIDEO_URL = "arg_video_url"
        private const val ARG_VIDEO_DURATION = "arg_video_duration"
        private const val ARG_VIDEO_VIEW_COUNT = "arg_video_view_count"
        private const val ARG_VIDEO_LIKE_COUNT = "arg_video_like_count"

        fun newInstance(
            video: VideoItem
        ): ShareBottomSheetFragment {
            return ShareBottomSheetFragment().apply {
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
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.bottom_sheet_share, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 分享给好友 - 不在这里上报，等待 ShareFriendsBottomSheetFragment 分享成功后再上报
        view.findViewById<LinearLayout>(R.id.layoutShareToFriend).setOnClickListener {
            video?.let { v ->
                onShareToFriendListener?.invoke(v)
                dismiss()
            }
        }

        // 生成分享链接 - 调用API保存分享记录后再上报
        view.findViewById<LinearLayout>(R.id.layoutShareLink).setOnClickListener {
            video?.let { v ->
                generateShareLink(v)
                // 调用API保存分享记录
                saveShareRecord(v, ShareType.LINK.value) { newShareCount ->
                    onShareLinkListener?.invoke(v, newShareCount)
                }
                dismiss()
            }
        }

        // 分享到其他平台 - 调用API保存分享记录后再上报
        view.findViewById<LinearLayout>(R.id.layoutSharePlatform).setOnClickListener {
            video?.let { v ->
                shareToPlatform(v)
                // 调用API保存分享记录
                saveShareRecord(v, ShareType.PLATFORM.value) { newShareCount ->
                    onSharePlatformListener?.invoke(v, newShareCount)
                }
                dismiss()
            }
        }

        // 取消按钮
        view.findViewById<MaterialButton>(R.id.btnCancel).setOnClickListener {
            dismiss()
        }
    }

    /**
     * 生成分享链接
     */
    private fun generateShareLink(video: VideoItem) {
        // 生成分享链接（这里可以调用后端API获取分享码）
        val shareUrl = "https://tiktok.com/video/${video.videoId}"

        // 复制到剪贴板
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("分享链接", shareUrl)
        clipboard.setPrimaryClip(clip)

        UnifiedToast.showCenter(requireContext(), "链接已复制", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
    }

    /**
     * 保存分享记录到后端
     */
    private fun saveShareRecord(video: VideoItem, shareType: Int, onSuccess: (Long) -> Unit) {
        val prefs = requireContext().getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", 0)

        if (userId <= 0) {
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val shareApi = ApiClient.createService(ShareApiService::class.java)
                val response = shareApi.saveShare(
                    ShareRequest(
                        senderId = userId,
                        videoId = video.videoId,
                        shareType = shareType,
                        message = "分享了视频: ${video.title ?: ""}"
                    )
                )

                if (response.isSuccessful && response.body()?.data != null) {
                    val newShareCount = response.body()!!.data!!.shareCount
                    // 上报分享行为
                    BehaviorReporter.reportShare(video.videoId, shareType)
                    // 回调传递新的分享数
                    onSuccess(newShareCount)
                } else {
                    // 即使保存失败，也上报行为并使用本地计算的值
                    BehaviorReporter.reportShare(video.videoId, shareType)
                    onSuccess(video.shareCount + 1)
                }
            } catch (e: Exception) {
                // 即使API调用失败，也上报行为
                BehaviorReporter.reportShare(video.videoId, shareType)
                onSuccess(video.shareCount + 1)
            }
        }
    }

    /**
     * 分享到其他平台
     */
    private fun shareToPlatform(video: VideoItem) {
        val shareText = "快来看看这个视频: ${video.title ?: ""}"
        val shareUrl = "https://tiktok.com/video/${video.videoId}"

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "$shareText\n$shareUrl")
        }

        startActivity(Intent.createChooser(shareIntent, "分享到"))
    }

    /**
     * 设置分享给好友的回调
     */
    fun setOnShareToFriendListener(listener: (VideoItem) -> Unit) {
        onShareToFriendListener = listener
    }

    /**
     * 设置分享链接的回调
     */
    fun setOnShareLinkListener(listener: (VideoItem, Long) -> Unit) {
        onShareLinkListener = listener
    }

    /**
     * 设置分享平台的回调
     */
    fun setOnSharePlatformListener(listener: (VideoItem, Long) -> Unit) {
        onSharePlatformListener = listener
    }
}
