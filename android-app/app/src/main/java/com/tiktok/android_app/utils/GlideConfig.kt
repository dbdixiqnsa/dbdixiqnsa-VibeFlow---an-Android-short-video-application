package com.tiktok.android_app.utils

import android.content.Context
import com.bumptech.glide.Glide
import com.bumptech.glide.GlideBuilder
import com.bumptech.glide.Registry
import com.bumptech.glide.annotation.GlideModule
import com.bumptech.glide.load.engine.cache.InternalCacheDiskCacheFactory
import com.bumptech.glide.load.engine.cache.LruResourceCache
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.bumptech.glide.module.AppGlideModule
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Glide 配置类
 * 配置网络请求和缓存策略
 */
@GlideModule
class GlideConfig : AppGlideModule() {
    
    override fun applyOptions(context: Context, builder: GlideBuilder) {
        // 设置内存缓存大小 (50MB)
        val memoryCacheSizeBytes = 1024 * 1024 * 50L
        builder.setMemoryCache(LruResourceCache(memoryCacheSizeBytes))
        
        // 设置磁盘缓存大小 (200MB)
        val diskCacheSizeBytes = 1024 * 1024 * 200L
        builder.setDiskCache(InternalCacheDiskCacheFactory(context, diskCacheSizeBytes))
    }
    
    override fun registerComponents(context: Context, glide: Glide, registry: Registry) {
        // 配置 OkHttpClient 用于网络请求
        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val request = chain.request()
                val response = chain.proceed(request)
                
                // 如果请求失败，进行重试
                if (!response.isSuccessful && response.code in 500..599) {
                    response.close()
                    // 等待1秒后重试
                    Thread.sleep(1000)
                    chain.proceed(request)
                } else {
                    response
                }
            }
            .build()
        
        // 注册 OkHttpClient
        registry.replace(GlideUrl::class.java, java.io.InputStream::class.java, 
            com.bumptech.glide.load.model.stream.HttpGlideUrlLoader.Factory())
    }
    
    override fun isManifestParsingEnabled(): Boolean {
        return false
    }
}
