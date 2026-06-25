package com.tiktok.android_app.network

import android.content.Context
import android.content.Intent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import okhttp3.Interceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import com.google.gson.FieldNamingPolicy
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonWriter
import com.google.gson.TypeAdapter
import com.google.gson.TypeAdapterFactory
import com.google.gson.reflect.TypeToken
import com.tiktok.android_app.model.Video
import java.lang.reflect.Type
import java.util.concurrent.TimeUnit
import java.nio.charset.StandardCharsets

/**
 * API客户端配置
 * 严格按照文档中的API设计规范
 */
object ApiClient {

    // 基础URL - 连接到后端服务器
    // API Gateway: use gateway port 8080 as single entry point for all services
    private const val BASE_URL = "http://YOUR_SERVER_IP:8080/api/v1/" // 直接使用IP地址

    // AI服务基础URL
    private const val AI_BASE_URL = "http://YOUR_SERVER_IP:8092/"

    // 商家后台基础URL - 通过公网IP直接访问
    private const val MERCHANT_BASE_URL = "http://YOUR_SERVER_IP:8087/" // 商家后台端口 - 已映射到本地8087

    // 商城服务直接访问URL（绕过API Gateway，用于调试接口）
    private const val MALL_DIRECT_URL = "http://YOUR_SERVER_IP:8090/api/v1/"

    // 超时配置 - 增加超时时间以处理网络延迟
    private const val CONNECT_TIMEOUT = 60L
    private const val READ_TIMEOUT = 60L
    private const val WRITE_TIMEOUT = 60L

    // 用于获取认证token的context（公开访问，供其他组件使用）
    var appContext: Context? = null
        private set

    /**
     * 初始化API客户端（需要在Application中调用）
     */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT, TimeUnit.SECONDS)
        .writeTimeout(WRITE_TIMEOUT, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true) // 连接失败时重试
        .addInterceptor(createAuthInterceptor())
        .addInterceptor(createLoggingInterceptor())
        .addInterceptor(createTokenRefreshInterceptor())
        .addInterceptor(createRetryInterceptor()) // 添加重试拦截器
        .addInterceptor(UserStatusInterceptor.create()) // 添加用户状态检测拦截器（检测封禁）
        .addInterceptor(Interceptor { chain ->
            val originalRequest = chain.request()
            val newRequest = originalRequest.newBuilder()
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("Accept", "application/json; charset=UTF-8")
                .build()
            chain.proceed(newRequest)
        })
        .build()

    // 配置Gson以包含null值，确保所有字段都被序列化
    private val gson = GsonBuilder()
        .serializeNulls()
        .create()

    // 推荐服务专用Gson：使用蛇形命名策略，与Go后端的 json:"snake_case" 标签匹配
    // 例如 videoId → video_id，viewCount → view_count，hasMore → has_more
    // 同时注册自定义的类型适配器来处理 tags 字段（后端返回JSON字符串，前端期望List）
    private val recommendGson = GsonBuilder()
        .serializeNulls()
        .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
        .registerTypeAdapterFactory(VideoTagsTypeAdapterFactory())
        .create()

    /**
     * 自定义 TypeAdapterFactory：处理 Video 类中的 tags 字段
     * 后端 Go 服务返回的 tags 是 JSON 字符串格式（如 "[\"tag1\", \"tag2\"]"）
     * 而 Android 端 Video 模型期望的是 List<String>
     */
    private class VideoTagsTypeAdapterFactory : TypeAdapterFactory {
        override fun <T> create(gson: Gson, typeToken: TypeToken<T>): TypeAdapter<T>? {
            if (typeToken.rawType != Video::class.java) {
                return null
            }

            val delegateAdapter = gson.getDelegateAdapter(this, typeToken)
            val defaultAdapter = delegateAdapter ?: return null

            return object : TypeAdapter<T>() {
                override fun write(out: JsonWriter, value: T?) {
                    defaultAdapter.write(out, value)
                }

                override fun read(reader: JsonReader): T? {
                    // 使用 Gson 自带的包装方式读取
                    val buffer = com.google.gson.internal.Streams.parse(reader)
                    if (!buffer.isJsonObject) {
                        return defaultAdapter.fromJsonTree(buffer)
                    }

                    val jsonObject = buffer.asJsonObject
                    val tagsElement = jsonObject.get("tags")

                    // 如果 tags 是字符串，尝试解析为数组
                    if (tagsElement != null && tagsElement.isJsonPrimitive && tagsElement.asJsonPrimitive.isString) {
                        val tagsStr = tagsElement.asString
                        try {
                            val parsedTags = JsonParser.parseString(tagsStr)
                            if (parsedTags.isJsonArray) {
                                jsonObject.remove("tags")
                                jsonObject.add("tags", parsedTags)
                            }
                        } catch (e: Exception) {
                            // 解析失败，保持原样
                        }
                    }

                    return defaultAdapter.fromJsonTree(jsonObject)
                }
            }
        }
    }

    private val retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    // AI服务专用Retrofit实例
    private val aiRetrofit = Retrofit.Builder()
        .baseUrl(AI_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    // 推荐服务专用OkHttpClient（包含响应体日志拦截器，便于调试JSON解析问题）
    private val recommendOkHttpClient = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT, TimeUnit.SECONDS)
        .writeTimeout(WRITE_TIMEOUT, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(createAuthInterceptor())
        .addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.HEADERS })
        .addInterceptor(createTokenRefreshInterceptor())
        .addInterceptor(createRetryInterceptor())
        .addInterceptor(UserStatusInterceptor.create()) // 添加用户状态检测拦截器（检测封禁）
        .addInterceptor(Interceptor { chain ->
            val originalRequest = chain.request()
            val newRequest = originalRequest.newBuilder()
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("Accept", "application/json; charset=UTF-8")
                .build()
            chain.proceed(newRequest)
        })
        .build()

    // 推荐服务专用Retrofit实例（使用蛇形命名策略解析Go服务返回的JSON）
    private val recommendRetrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(recommendOkHttpClient)
        .addConverterFactory(GsonConverterFactory.create(recommendGson))
        .build()

    // 商家后台专用retrofit实例（使用认证拦截器）
    private val merchantOkHttpClient = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT, TimeUnit.SECONDS)
        .writeTimeout(WRITE_TIMEOUT, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(createAuthInterceptor())
        .addInterceptor(createLoggingInterceptor())
        .addInterceptor(createRetryInterceptor())
        .addInterceptor(Interceptor { chain ->
            val originalRequest = chain.request()
            val newRequest = originalRequest.newBuilder()
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("Accept", "application/json; charset=UTF-8")
                .build()
            chain.proceed(newRequest)
        })
        .build()

    private val merchantRetrofit = Retrofit.Builder()
        .baseUrl(MERCHANT_BASE_URL)
        .client(merchantOkHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    /**
     * 创建API服务
     */
    fun <T> createService(serviceClass: Class<T>): T {
        return retrofit.create(serviceClass)
    }

    /**
     * 创建商城调试服务API（直接访问商城服务，绕过API Gateway）
     */
    private val mallDebugRetrofit = Retrofit.Builder()
        .baseUrl(MALL_DIRECT_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    fun <T> createMallDebugService(serviceClass: Class<T>): T {
        return mallDebugRetrofit.create(serviceClass)
    }

    /**
     * 创建AI服务API
     */
    fun <T> createAiService(serviceClass: Class<T>): T {
        return aiRetrofit.create(serviceClass)
    }

    /**
     * 获取AI服务基础URL（用于SSE连接）
     */
    fun getAiBaseUrl(): String {
        return AI_BASE_URL
    }

    /**
     * 获取AI服务API实例
     */
    fun getAiApiService(): AiApiService {
        return createAiService(AiApiService::class.java)
    }

    /**
     * 创建推荐服务API（使用蛇形命名Gson，与Go后端JSON格式匹配）
     */
    fun <T> createRecommendService(serviceClass: Class<T>): T {
        return recommendRetrofit.create(serviceClass)
    }

    /**
     * 创建商家后台API服务
     */
    fun <T> createMerchantService(serviceClass: Class<T>): T {
        return merchantRetrofit.create(serviceClass)
    }

    /**
     * 获取优惠券API服务
     */
    fun getCouponApi(): CouponApi {
        return createService(CouponApi::class.java)
    }
    
    /**
     * 创建日志拦截器
     */
    private fun createLoggingInterceptor(): HttpLoggingInterceptor {
        return HttpLoggingInterceptor().apply {
            // 生产环境使用 HEADERS 级别，避免将大响应体读入内存导致 OOM
            // BODY 级别会读取整个响应体，对于大文件上传会导致内存溢出
            level = HttpLoggingInterceptor.Level.HEADERS
        }
    }
    
    /**
     * 创建认证拦截器
     * 添加JWT Token等认证信息
     */
    private fun createAuthInterceptor(): okhttp3.Interceptor {
        return okhttp3.Interceptor { chain ->
            val originalRequest = chain.request()
            val requestBuilder = originalRequest.newBuilder()

            // 添加认证头
            val token = getAuthToken()
            android.util.Log.d("ApiClient", "Auth token: ${if (token.isNotEmpty()) "present (${token.length} chars)" else "empty"}")
            if (token.isNotEmpty()) {
                requestBuilder.addHeader("Authorization", "Bearer $token")
                android.util.Log.d("ApiClient", "Added Authorization header: Bearer ${token.take(20)}...")
            } else {
                android.util.Log.w("ApiClient", "No auth token found for request: ${originalRequest.url}")
            }

            // 添加通用请求头
            requestBuilder.addHeader("Content-Type", "application/json")
            requestBuilder.addHeader("Accept", "application/json")
            requestBuilder.addHeader("User-Agent", "TikTok-Android/1.0.0")

            chain.proceed(requestBuilder.build())
        }
    }
    
    /**
     * 监听响应头中的新 token，如果后端发来了 X-Access-Token，则替换本地存储的 user_token
     */
    private fun createTokenRefreshInterceptor(): okhttp3.Interceptor {
        return okhttp3.Interceptor { chain ->
            val request = chain.request()
            val response = chain.proceed(request)
            
            // 检查是否有新的 token（只检查头信息，不读取响应体）
            // 注意：只有当响应成功时才处理 token
            if (response.isSuccessful) {
                try {
                    val newToken = response.header("X-Access-Token")
                    if (!newToken.isNullOrBlank()) {
                        appContext?.let { ctx ->
                            val prefs = ctx.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                            prefs.edit().putString("user_token", newToken).apply()
                            android.util.Log.d("ApiClient", "Refreshed stored user_token from response header")
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ApiClient", "Failed to refresh token from response header", e)
                }
            }
            response
        }
    }

    /**
     * 创建重试拦截器：处理临时性网络错误
     */
    private fun createRetryInterceptor(): okhttp3.Interceptor {
        return okhttp3.Interceptor { chain ->
            var lastException: Exception? = null
            val maxRetries = 3

            for (attempt in 1..maxRetries) {
                try {
                    val response = chain.proceed(chain.request())
                    if (response.isSuccessful) {
                        return@Interceptor response
                    } else {
                        // 如果是服务器错误（5xx），则重试
                        if (response.code >= 500) {
                            response.close()
                            android.util.Log.w("ApiClient", "Server error ${response.code}, attempt $attempt of $maxRetries")
                            if (attempt < maxRetries) {
                                Thread.sleep(1000L * attempt) // 指数退避
                                continue
                            }
                        }
                        return@Interceptor response
                    }
                } catch (e: Exception) {
                    lastException = e
                    android.util.Log.w("ApiClient", "Request failed: ${e.message}, attempt $attempt of $maxRetries")
                    if (attempt < maxRetries) {
                        Thread.sleep(1000L * attempt) // 指数退避
                    }
                }
            }
            throw lastException ?: Exception("Request failed after $maxRetries attempts")
        }
    }

    private fun getAuthToken(): String {
        return try {
            appContext?.let { ctx ->
                val prefs = ctx.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                prefs.getString("user_token", "") ?: ""
            } ?: ""
        } catch (e: Exception) {
            android.util.Log.e("ApiClient", "Error getting auth token", e)
            ""
        }
    }
}
