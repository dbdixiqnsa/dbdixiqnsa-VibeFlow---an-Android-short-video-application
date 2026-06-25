package com.tiktok.android_app.utils

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.RequestOptions
import java.util.concurrent.TimeUnit
import android.util.Log

/**
 * 图片加载工具类
 * 使用Glide加载网络图片，支持超时重试机制
 */
object ImageLoader {
    
    // 重试配置
    private const val MAX_RETRY_COUNT = 3
    private const val RETRY_DELAY_MS = 1000L
    private const val TIMEOUT_MS = 60000L // 60秒超时
    
    private val handler = Handler(Looper.getMainLooper())
    
    /**
     * 加载图片到ImageView（带重试机制）
     */
    fun loadImage(context: Context, url: String, imageView: ImageView) {
        // 先清除可能残留的Glide请求，避免显示上一个ImageView的图片（缓存/占位）
        Glide.with(context).clear(imageView)
        // 处理常见无效 URL（空白、字符串 "null"、"0"、"default" 等）
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank() || trimmedUrl.equals("null", true) || trimmedUrl == "0" || trimmedUrl.equals("default", true)) {
            imageView.setImageResource(com.tiktok.android_app.R.drawable.default_user_photo)
            return
        }
        loadImageWithRetry(context, url, imageView, 0)
    }
    
    /**
     * 加载圆形图片（优化版本，用于列表）
     */
    fun loadCircleImageOptimized(context: Context, url: String, imageView: ImageView) {
        // 清除现有请求，确保占位图/默认头像正确显示
        Glide.with(context).clear(imageView)
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank() || trimmedUrl.equals("null", true) || trimmedUrl == "0" || trimmedUrl.equals("default", true)) {
            Log.d("ImageLoader", "loadCircleImageOptimized: using local default for invalid url='$url'")
            imageView.setImageResource(com.tiktok.android_app.R.drawable.default_user_photo)
            return
        }
        val requestOptions = RequestOptions()
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .circleCrop()
            .placeholder(com.tiktok.android_app.R.drawable.default_user_photo)
            .error(com.tiktok.android_app.R.drawable.default_user_photo)
            .timeout(10000) // 减少超时时间到10秒
            .skipMemoryCache(false) // 启用内存缓存
            // 不限制图片尺寸，保留原始清晰度
        
        Glide.with(context)
            .load(url)
            .apply(requestOptions)
            .into(imageView)
    }
    
    /**
     * 带重试机制的图片加载
     */
    private fun loadImageWithRetry(context: Context, url: String, imageView: ImageView, retryCount: Int) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank() || trimmedUrl.equals("null", true) || trimmedUrl == "0" || trimmedUrl.equals("default", true)) {
            Log.d("ImageLoader", "loadImageWithRetry: using local default for invalid url='$url'")
            imageView.setImageResource(com.tiktok.android_app.R.drawable.default_user_photo)
            return
        }
        // 清除 ImageView 上可能存在的旧请求，避免短时间内显示错误图片
        Glide.with(context).clear(imageView)
        val requestOptions = RequestOptions()
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .centerCrop()
            .placeholder(com.tiktok.android_app.R.drawable.default_user_photo)
            .error(com.tiktok.android_app.R.drawable.default_user_photo)
            .timeout(TIMEOUT_MS.toInt())
        
        Glide.with(context)
            .load(url)
            .apply(requestOptions)
            .into(object : com.bumptech.glide.request.target.CustomTarget<android.graphics.drawable.Drawable>() {
                override fun onResourceReady(
                    resource: android.graphics.drawable.Drawable,
                    transition: com.bumptech.glide.request.transition.Transition<in android.graphics.drawable.Drawable>?
                ) {
                    imageView.setImageDrawable(resource)
                }
                
                override fun onLoadFailed(errorDrawable: android.graphics.drawable.Drawable?) {
                    if (retryCount < MAX_RETRY_COUNT) {
                        // 延迟重试
                        handler.postDelayed({
                            loadImageWithRetry(context, url, imageView, retryCount + 1)
                        }, RETRY_DELAY_MS * (retryCount + 1)) // 递增延迟
                    } else {
                        // 最终失败，显示错误图片
                        imageView.setImageResource(android.R.drawable.ic_menu_report_image)
                    }
                }
                
                override fun onLoadCleared(placeholder: android.graphics.drawable.Drawable?) {
                    // 清理资源
                }
            })
    }
    
    /**
     * 带重试机制的圆形图片加载
     */
    private fun loadCircleImageWithRetry(context: Context, url: String, imageView: ImageView, retryCount: Int) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank() || trimmedUrl.equals("null", true) || trimmedUrl == "0" || trimmedUrl.equals("default", true)) {
            Log.d("ImageLoader", "loadCircleImageWithRetry: using local default for invalid url='$url'")
            imageView.setImageResource(com.tiktok.android_app.R.drawable.default_user_photo)
            return
        }
        // 清除 ImageView 上可能存在的旧请求，避免短时间内显示错误图片
        Glide.with(context).clear(imageView)
        val requestOptions = RequestOptions()
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .circleCrop()
            .placeholder(com.tiktok.android_app.R.drawable.default_user_photo)
            .error(com.tiktok.android_app.R.drawable.default_user_photo)
            .timeout(TIMEOUT_MS.toInt())
        
        Glide.with(context)
            .load(url)
            .apply(requestOptions)
            .into(object : com.bumptech.glide.request.target.CustomTarget<android.graphics.drawable.Drawable>() {
                override fun onResourceReady(
                    resource: android.graphics.drawable.Drawable,
                    transition: com.bumptech.glide.request.transition.Transition<in android.graphics.drawable.Drawable>?
                ) {
                    imageView.setImageDrawable(resource)
                }
                
                override fun onLoadFailed(errorDrawable: android.graphics.drawable.Drawable?) {
                    if (retryCount < MAX_RETRY_COUNT) {
                        // 延迟重试
                        handler.postDelayed({
                            loadCircleImageWithRetry(context, url, imageView, retryCount + 1)
                        }, RETRY_DELAY_MS * (retryCount + 1)) // 递增延迟
                    } else {
                        // 最终失败，显示错误图片
                        imageView.setImageResource(android.R.drawable.ic_menu_report_image)
                    }
                }
                
                override fun onLoadCleared(placeholder: android.graphics.drawable.Drawable?) {
                    // 清理资源
                }
            })
    }
    
    /**
     * 预加载图片到缓存
     */
    fun preloadImage(context: Context, url: String) {
        Glide.with(context)
            .load(url)
            .apply(RequestOptions()
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .timeout(TIMEOUT_MS.toInt()))
            .preload()
    }

    /**
     * 以保持原始宽高比的方式加载图片（fitCenter），用于封面预览
     */
    fun loadImageFitCenter(context: Context, url: String, imageView: ImageView) {
        Glide.with(context).clear(imageView)
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank() || trimmedUrl.equals("null", true) || trimmedUrl == "0" || trimmedUrl.equals("default", true)) {
            imageView.setImageResource(com.tiktok.android_app.R.drawable.default_user_photo)
            return
        }
        val requestOptions = RequestOptions()
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .fitCenter()
            .placeholder(com.tiktok.android_app.R.drawable.default_user_photo)
            .error(com.tiktok.android_app.R.drawable.default_user_photo)
            .timeout(TIMEOUT_MS.toInt())

        Glide.with(context)
            .load(url)
            .apply(requestOptions)
            .into(imageView)
    }

    /**
     * 优先从本地缓存加载圆形头像（避免网络请求），如果缓存未命中再回退到网络加载。
     */
    fun loadCircleImageFromCacheFirst(context: Context, url: String, imageView: ImageView) {
        Glide.with(context).clear(imageView)
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank() || trimmedUrl.equals("null", true) || trimmedUrl == "0" || trimmedUrl.equals("default", true)) {
            imageView.setImageResource(com.tiktok.android_app.R.drawable.default_user_photo)
            return
        }

        val requestOptions = RequestOptions()
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .circleCrop()
            .placeholder(com.tiktok.android_app.R.drawable.default_user_photo)
            .error(com.tiktok.android_app.R.drawable.default_user_photo)
            .timeout(TIMEOUT_MS.toInt())

        // 先尝试仅从本地缓存读取
        Glide.with(context)
            .load(url)
            .onlyRetrieveFromCache(true)
            .apply(requestOptions)
            .into(object : com.bumptech.glide.request.target.CustomTarget<android.graphics.drawable.Drawable>() {
                override fun onResourceReady(resource: android.graphics.drawable.Drawable, transition: com.bumptech.glide.request.transition.Transition<in android.graphics.drawable.Drawable>?) {
                    imageView.setImageDrawable(resource)
                }

                override fun onLoadFailed(errorDrawable: android.graphics.drawable.Drawable?) {
                    // 缓存未命中，回退到正常网络加载并更新缓存
                    loadCircleImageOptimized(context, url, imageView)
                }

                override fun onLoadCleared(placeholder: android.graphics.drawable.Drawable?) {}
            })
    }
    
    /**
     * 加载普通图片，优先从缓存加载（用于背景封面等普通图片）
     */
    fun loadImageFromCacheFirst(context: Context, url: String, imageView: ImageView) {
        Glide.with(context).clear(imageView)
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank() || trimmedUrl.equals("null", true) || trimmedUrl == "0" || trimmedUrl.equals("default", true)) {
            imageView.setImageResource(com.tiktok.android_app.R.drawable.background)
            return
        }

        val requestOptions = RequestOptions()
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .placeholder(com.tiktok.android_app.R.drawable.background)
            .error(com.tiktok.android_app.R.drawable.background)
            .timeout(TIMEOUT_MS.toInt())

        // 先尝试仅从本地缓存读取
        Glide.with(context)
            .load(url)
            .onlyRetrieveFromCache(true)
            .apply(requestOptions)
            .into(object : com.bumptech.glide.request.target.CustomTarget<android.graphics.drawable.Drawable>() {
                override fun onResourceReady(resource: android.graphics.drawable.Drawable, transition: com.bumptech.glide.request.transition.Transition<in android.graphics.drawable.Drawable>?) {
                    imageView.setImageDrawable(resource)
                }

                override fun onLoadFailed(errorDrawable: android.graphics.drawable.Drawable?) {
                    // 缓存未命中，回退到正常网络加载并更新缓存
                    loadImageFitCenter(context, url, imageView)
                }

                override fun onLoadCleared(placeholder: android.graphics.drawable.Drawable?) {}
            })
    }
    
    /**
     * 清理图片缓存
     */
    fun clearCache(context: Context) {
        Glide.get(context).clearMemory()
        Thread {
            Glide.get(context).clearDiskCache()
        }.start()
    }

    /**
     * 强制刷新图片缓存
     * 通过清除内存缓存和添加时间戳参数来强制重新加载图片
     */
    fun invalidateImageCache(context: Context) {
        try {
            // 清除内存缓存
            Glide.get(context).clearMemory()

            // 注意：Glide的磁盘缓存清除较为复杂且不稳定
            // 这里主要通过内存缓存清除来确保UI立即更新
        } catch (e: Exception) {
            // 忽略清除缓存时的异常
        }
    }

    /**
     * 创建带时间戳的URL来强制重新加载（已弃用，建议使用invalidateImageCache）
     */
    @Deprecated("Use invalidateImageCache instead")
    fun clearImageCache(context: Context, url: String) {
        invalidateImageCache(context)
    }
}
