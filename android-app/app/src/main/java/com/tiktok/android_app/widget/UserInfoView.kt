package com.tiktok.android_app.widget

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.User
import com.tiktok.android_app.utils.ImageLoader

/**
 * 用户信息显示组件
 * 显示用户头像、昵称、描述等信息
 */
class UserInfoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {
    
    private lateinit var avatarImageView: CircleImageView
    private lateinit var nicknameTextView: TextView
    private lateinit var titleTextView: TextView
    private lateinit var descriptionTextView: TextView
    private lateinit var followButton: TextView
    
    init {
        initView()
    }
    
    private fun initView() {
        LayoutInflater.from(context).inflate(R.layout.widget_user_info, this, true)
        
        avatarImageView = findViewById(R.id.avatarImageView)
        nicknameTextView = findViewById(R.id.nicknameTextView)
        titleTextView = findViewById(R.id.titleTextView)
        descriptionTextView = findViewById(R.id.descriptionTextView)
        followButton = findViewById(R.id.followButton)
        
        // 设置关注按钮点击事件
        followButton.setOnClickListener {
            onFollowClick()
        }
    }
    
    /**
     * 设置用户数据
     */
    fun setUserData(user: User, title: String, description: String) {
        // 加载头像
        ImageLoader.loadImage(context, user.avatar ?: "", avatarImageView)
        
        // 设置昵称
        nicknameTextView.text = user.nickname
        
        // 设置标题
        titleTextView.text = title
        
        // 设置描述
        descriptionTextView.text = description
        
        // 设置关注按钮状态
        updateFollowButton(user.isFollowed)
    }
    
    /**
     * 更新关注按钮状态
     */
    private fun updateFollowButton(isFollowed: Boolean) {
        if (isFollowed) {
            followButton.text = "已关注"
            followButton.setBackgroundResource(R.drawable.bg_followed_button)
            followButton.setTextColor(context.getColor(R.color.white))
        } else {
            followButton.text = "关注"
            followButton.setBackgroundResource(R.drawable.bg_follow_button)
            followButton.setTextColor(context.getColor(R.color.white))
        }
    }
    
    /**
     * 关注按钮点击回调
     */
    private fun onFollowClick() {
        // 这里可以处理关注逻辑
        // 可以添加动画效果
    }
}
