package com.tiktok.android_app.data

import com.tiktok.android_app.model.User
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.model.Comment
import com.tiktok.android_app.model.FriendPost
import com.tiktok.android_app.model.FriendStory
import com.tiktok.android_app.model.MessageThread
import com.tiktok.android_app.model.ProfileSummary

/**
 * 模拟数据生成器
 * 根据开发文档中的数据结构生成模拟数据
 * 注意：为了兼容性，部分数据使用JSON字符串格式
 */
object MockDataGenerator {
    
    // 使用Google Cloud Storage的公开测试视频
    private val localVideoPaths = listOf(
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/SubaruOutbackOnStreetAndDirt.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/VolkswagenGTIReview.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/WeAreGoingOnBullrun.mp4",
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/WhatCarCanYouGetForAGrand.mp4"
    )
    
    // 模拟用户数据
    private val mockUsers = listOf(
        User(
            userId = 1L,
            username = "xiaomei_2024",
            nickname = "小明",
            avatar = "",
            gender = 2,
            birthday = "1995-06-15",
            signature = "生活需要仪式感",
            followCount = 156L,
            followerCount = 2340L,
            videoCount = 23L,
            likeCount = 15600L,
            isFollowed = false,
            createdAt = "2023-01-15T10:30:00Z",
            updatedAt = "2024-10-22T12:54:00Z"
        ),
        User(
            userId = 2L,
            username = "traveler_world", 
            nickname = "旅行达人",
            avatar = "",
            gender = 1,
            birthday = "1992-03-20",
            signature = "世界那么大，我想去看看",
            followCount = 89L,
            followerCount = 5670L,
            videoCount = 45L,
            likeCount = 23400L,
            isFollowed = true,
            createdAt = "2023-02-10T14:20:00Z",
            updatedAt = "2024-10-22T12:54:00Z"
        ),
        User(
            userId = 3L,
            username = "food_lover",
            nickname = "美食博主",
            avatar = "",
            gender = 2,
            birthday = "1998-08-12",
            signature = "唯有美食不可辜负",
            followCount = 234L,
            followerCount = 12300L,
            videoCount = 67L,
            likeCount = 45600L,
            isFollowed = false,
            createdAt = "2023-03-05T09:15:00Z",
            updatedAt = "2024-10-22T12:54:00Z"
        ),
        User(
            userId = 4L,
            username = "music_master",
            nickname = "音乐人",
            avatar = "",
            gender = 1,
            birthday = "1990-11-25",
            signature = "音乐是灵魂的语言",
            followCount = 345L,
            followerCount = 8900L,
            videoCount = 34L,
            likeCount = 67800L,
            isFollowed = true,
            createdAt = "2023-04-12T16:45:00Z",
            updatedAt = "2024-10-22T12:54:00Z"
        ),
        User(
            userId = 5L,
            username = "dance_queen",
            nickname = "舞蹈家",
            avatar = "",
            gender = 2,
            birthday = "1996-05-12",
            signature = "舞蹈是我的灵魂",
            followCount = 203L,
            followerCount = 4500L,
            videoCount = 67L,
            likeCount = 20300L,
            isFollowed = false,
            createdAt = "2023-05-08T11:20:00Z",
            updatedAt = "2024-10-22T12:54:00Z"
        )
    )
    
    // 模拟视频标题
    private val videoTitles = listOf(
        "今天天气真好，出门走走",
        "分享一道简单易做的家常菜",
        "周末的悠闲时光",
        "记录生活中的美好瞬间",
        "新学会的舞蹈动作",
        "和朋友们的快乐时光",
        "今天的心情日记",
        "发现了一个超美的地方",
        "挑战30秒学会这个动作",
        "这个滤镜太绝了！",
        "姐妹们快来看",
        "今天也要加油呀",
        "记录美好生活",
        "这个角度绝了",
        "太治愈了吧"
    )
    
    // 模拟视频描述
    private val videoDescriptions = listOf(
        "阳光明媚的午后，心情也变得格外美好",
        "简单几步就能做出美味的家常菜，大家也试试吧！",
        "周末就是要好好放松，享受生活",
        "生活中的小确幸，值得被记录和分享",
        "新学的舞蹈，虽然还不够熟练，但很开心！",
        "和朋友们在一起的时光总是那么快乐",
        "今天心情不错，想和大家分享这份快乐",
        "这个地方真的太美了，强烈推荐给大家！",
        "30秒学会这个超简单的动作，新手也能轻松上手！",
        "这个滤镜效果太绝了，姐妹们快试试！",
        "姐妹们快来看，这个妆容教程太实用了！",
        "今天也要加油呀，每一天都要努力！",
        "记录美好生活，分享每一个精彩瞬间",
        "这个角度拍出来的照片太绝了，学到了！",
        "太治愈了吧，看完心情都变好了"
    )
    
    // 模拟视频标签 - List<String>格式
    private val videoTags = listOf(
        listOf("美好生活", "日常", "阳光"),
        listOf("美食", "家常菜", "烹饪教程"),
        listOf("周末", "放松", "生活记录"),
        listOf("小确幸", "分享", "美好瞬间"),
        listOf("舞蹈", "学习", "新技能"),
        listOf("朋友", "聚会", "快乐时光"),
        listOf("心情", "正能量", "分享快乐"),
        listOf("旅行", "美景", "推荐"),
        listOf("挑战", "教程", "30秒学会"),
        listOf("滤镜", "美颜", "拍照技巧"),
        listOf("美妆", "教程", "实用技巧"),
        listOf("正能量", "加油", "励志"),
        listOf("记录", "生活", "精彩瞬间"),
        listOf("拍照", "技巧", "角度"),
        listOf("治愈", "心情", "放松")
    )
    
    // 用于生成唯一ID的计数器
    private var videoIdCounter = 0L
    
    /**
     * 生成模拟视频数据
     */
    fun generateMockVideos(): List<Video> {
        return localVideoPaths.mapIndexed { index, videoPath ->
            val user = mockUsers[index % mockUsers.size]
            val title = videoTitles[index % videoTitles.size]
            val description = videoDescriptions[index % videoDescriptions.size]
            val tags = videoTags[index % videoTags.size]
            
            val uniqueVideoId = ++videoIdCounter
            
            Video(
                videoId = uniqueVideoId,
                userId = user.userId,
                title = title,
                description = description,
                cover = videoPath,
                videoUrl = videoPath,
                duration = (30 + (index * 15)).toLong(),
                size = (50 + (index * 20)) * 1024 * 1024L,
                width = 720,
                height = 1280,
                fps = 30,
                bitrate = 2000000L,
                format = "mp4",
                tags = tags,
                privacy = 0,
                status = 2,
                viewCount = (1000 + (index * 500)).toLong(),
                likeCount = (50 + (index * 25)).toLong(),
                commentCount = (10 + (index * 5)).toLong(),
                shareCount = (5 + (index * 2)).toLong(),
                favoriteCount = (20 + (index * 8)).toLong(),
                isLiked = index % 2 == 0,
                isFavorited = index % 3 == 0,
                createdAt = "2024-10-22T${String.format("%02d", 10 + index)}:30:00Z",
                author = user
            )
        }
    }
    
    /**
     * 生成模拟评论数据
     */
    fun generateMockComments(videoId: Long): List<Comment> {
        val commentContents = listOf(
            "太棒了！", "学到了，谢谢分享", "好美啊！", "太有才了！",
            "这个角度拍得真好", "音乐很好听", "太可爱了！",
            "学到了新技能", "这个滤镜好好看", "太厉害了！"
        )
        
        val commentUsers = mockUsers.take(5)
        
        return (1..10).map { index ->
            val user = commentUsers[index % commentUsers.size]
            Comment(
                commentId = (videoId * 100 + index).toLong(),
                videoId = videoId,
                userId = user.userId,
                content = commentContents[index % commentContents.size],
                parentId = 0L,
                replyToUserId = 0L,
                likeCount = (100 + index * 50).toLong(),
                replyCount = if (index % 2 == 0) (3 + index % 5).toLong() else 0L,
                status = 1,
                createdAt = "2024-10-22T${String.format("%02d", 12 + index)}:00:00Z",
                updatedAt = "2024-10-22T${String.format("%02d", 12 + index)}:00:00Z",
                user = user,
                replyToUser = null,
                isLiked = index % 2 == 0,
                location = null
            )
        }
    }
    
    /**
     * 生成回复评论数据
     */
    fun generateReplyComments(parentComment: Comment, replyCount: Int): List<Comment> {
        val replyContents = listOf(
            "我觉得你说的不对", "我也这么觉得", "太有道理了！",
            "学到了，谢谢", "这个角度很独特", "太棒了！"
        )
        
        val replyUsers = mockUsers.take(3)
        
        return (1..replyCount).map { index ->
            val replyUser = replyUsers[index % replyUsers.size]
            Comment(
                commentId = parentComment.commentId * 1000 + index,
                videoId = parentComment.videoId,
                userId = replyUser.userId,
                content = replyContents[index % replyContents.size],
                parentId = parentComment.commentId,
                replyToUserId = parentComment.userId,
                likeCount = (10 + index * 5).toLong(),
                replyCount = 0L,
                status = 1,
                createdAt = "2024-10-22T13:00:00Z",
                updatedAt = "2024-10-22T13:00:00Z",
                user = replyUser,
                replyToUser = parentComment.user,
                isLiked = false,
                location = null
            )
        }
    }
    
    /**
     * 获取所有模拟用户
     */
    fun getAllMockUsers(): List<User> = mockUsers
    
    /**
     * 根据用户ID获取用户信息
     */
    fun getUserById(userId: Long): User? = mockUsers.find { it.userId == userId }

    /**
     * 生成朋友页顶部故事数据
     */
    fun generateFriendStories(): List<FriendStory> {
        val currentUser = mockUsers.first()
        return listOf(
            FriendStory(
                storyId = 1L,
                user = currentUser,
                badgeText = "发日常",
                isNew = true,
                isSelfStory = true
            )
        ) + mockUsers.mapIndexed { index, user ->
            FriendStory(
                storyId = 100 + index.toLong(),
                user = user,
                badgeText = when (index % 3) {
                    0 -> "互相关注"
                    1 -> "好友热推"
                    else -> "今日更新"
                },
                isNew = index % 2 == 0,
                isSelfStory = false
            )
        }
    }

    /**
     * 生成朋友页动态数据
     */
    fun generateFriendPosts(): List<FriendPost> {
        val coverSources = listOf(
            "https://picsum.photos/seed/campus/720/1280",
            "https://picsum.photos/seed/gym/720/1280",
            "https://picsum.photos/seed/coffee/720/1280",
            "https://picsum.photos/seed/travel/720/1280",
            "https://picsum.photos/seed/fashion/720/1280"
        )
        val locations = listOf("广州", "佛山", "北京", "杭州", "成都", "深圳")
        
        return mockUsers.mapIndexed { index, user ->
            FriendPost(
                postId = 200 + index.toLong(),
                user = user,
                location = locations[index % locations.size],
                description = videoDescriptions[index % videoDescriptions.size],
                mediaUrl = coverSources[index % coverSources.size],
                likeCount = 1200L + index * 250,
                commentCount = 120L + index * 33,
                publishedTime = "${1 + index}小时前",
                tagLine = "今日分享"
            )
        }
    }

    /**
     * 生成消息会话数据
     */
    fun generateMessageThreads(): List<MessageThread> {
        val snippets = listOf(
            "回复了你的评论", "互赞小助手: 打卡成功", "分享[评论]",
            "g", "分享[评论]", "已读"
        )
        val tags = listOf("互相关注", "粉丝", "同城", "校园", "精选", "新通知")
        
        return mockUsers.mapIndexed { index, user ->
            MessageThread(
                threadId = 300 + index.toLong(),
                user = user,
                lastMessage = snippets[index % snippets.size],
                timestamp = "21:${String.format("%02d", 1 + index)}",
                unreadCount = if (index % 3 == 0) index + 1 else 0,
                isMuted = index % 4 == 0,
                tag = tags[index % tags.size]
            )
        }
    }

    /**
     * 生成个人主页数据
     */
    fun getProfileSummary(): ProfileSummary {
        val currentUser = mockUsers.first()
        return ProfileSummary(
            user = currentUser,
            favoriteCount = 0,
            followerCount = 25,
            followingCount = 92,
            bio = "程序员",
            city = "广州",
            joinDays = 1365,
            topic = "程序员"
        )
    }
}
