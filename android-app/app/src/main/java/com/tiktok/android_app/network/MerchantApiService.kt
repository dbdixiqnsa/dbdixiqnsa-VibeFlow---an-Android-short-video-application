package com.tiktok.android_app.network

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * 商家后台相关的轻量 API（用于获取 store -> owner 映射等）
 *
 * 注意：后端返回的 JSON 为普通 Map 格式（{ "storeId": 1, "ownerUserId": 2 }），
 * 因此这里直接使用 Response<Map<String, Any>> 以匹配后端响应。
 */
interface MerchantApiService {

    @GET("api/chat/store/{storeId}/owner")
    suspend fun getStoreOwner(@Path("storeId") storeId: Long): Response<Map<String, Any>>

    @GET("api/chat/merchant/messages")
    suspend fun getMerchantMessages(@Query("userId") userId: Long,
                                    @Query("merchantUserId") merchantUserId: Long,
                                    @Query("limit") limit: Int = 50,
                                    @Query("offset") offset: Int = 0): Response<List<Map<String, Any>>>

}

