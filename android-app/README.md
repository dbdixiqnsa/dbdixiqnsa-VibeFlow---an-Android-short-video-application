# TikTok Android App

这是一个类似抖音的安卓原生短视频应用，使用Kotlin开发。

## 功能特性

- 🎥 全屏视频播放
- 📱 上下滑动切换视频
- ❤️ 点赞功能
- 💬 评论功能
- 📤 分享功能
- 👥 关注用户功能
- 🎵 音乐信息显示
- 📊 实时数据统计

## 技术栈

- **开发语言**: Kotlin
- **视频播放**: ExoPlayer
- **图片加载**: Glide
- **UI组件**: ViewPager2, ConstraintLayout
- **架构模式**: MVVM

## 项目结构

```
app/src/main/java/com/tiktok/android_app/
├── MainActivity.kt              # 主Activity
├── model/
│   └── Video.kt                 # 数据模型
├── ui/
│   └── VideoFragment.kt         # 视频播放Fragment
├── adapter/
│   └── VideoPagerAdapter.kt     # ViewPager适配器
└── data/
    └── MockDataGenerator.kt     # 模拟数据生成器
```

## 数据结构

根据开发文档，应用使用以下核心数据结构：

### 用户实体 (User)
- 用户ID、用户名、昵称、头像
- 性别、生日、个人签名
- 关注数、粉丝数、视频数、获赞数
- 关注状态、创建时间等

### 视频实体 (Video)
- 视频ID、标题、描述、封面
- 视频URL、时长、文件大小
- 分辨率、帧率、码率、格式
- 标签、隐私设置、状态
- 观看数、点赞数、评论数、分享数
- 作者信息等

## 模拟数据

应用使用本地视频文件作为模拟数据：

1. `C:\Users\Lgy\Desktop\f3a2519bbfe2bc754920c9172c14ab19.mp4`
2. `C:\Users\Lgy\Desktop\80478f6444e273e55c0bd4392fee074d.mp4`
3. `C:\Users\Lgy\Desktop\0f0184b32e4e1013a777b2a41b9c30b9.mp4`
4. `C:\Users\Lgy\Desktop\fa7f68136b19332dda0440d6d62747d1.mp4`

图片资源使用 `https://picsum.photos/` 生成随机图片。

## 运行说明

1. 确保Android Studio已安装
2. 打开项目根目录
3. 同步Gradle依赖
4. 连接Android设备或启动模拟器
5. 运行应用

## 注意事项

- 应用需要网络权限来加载图片资源
- 本地视频文件需要复制到设备存储中
- 建议在真机上测试以获得最佳体验

## 后续开发

- [ ] 实现真实的API接口调用
- [ ] 添加用户登录功能
- [ ] 实现视频上传功能
- [ ] 添加评论系统
- [ ] 实现推荐算法
- [ ] 添加直播功能
