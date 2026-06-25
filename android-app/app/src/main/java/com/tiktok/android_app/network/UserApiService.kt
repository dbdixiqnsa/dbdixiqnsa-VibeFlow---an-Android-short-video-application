package com.tiktok.android_app.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Multipart
import retrofit2.http.Part
import retrofit2.http.Path
import okhttp3.MultipartBody

/**
 * 用户API服务
 * 处理用户登录、注册、验证码等相关接口
 */
interface UserApiService {

    /**
     * 发送短信验证码
     */
    @POST("users/send-sms-code")
    suspend fun sendSmsCode(@Body request: SendSmsCodeRequest): Response<ApiResponse<SendSmsCodeResponse>>

    /**
     * 短信验证码登录
     */
    @POST("users/sms-login")
    suspend fun smsLogin(@Body request: SmsLoginRequest): Response<ApiResponse<LoginResponse>>

    /**
     * 用户名密码登录
     */
    @POST("users/username-login")
    suspend fun usernameLogin(@Body request: UsernameLoginRequest): Response<ApiResponse<LoginResponse>>

    /**
     * 邮箱登录
     */
    @POST("users/email-login")
    suspend fun emailLogin(@Body request: EmailLoginRequest): Response<ApiResponse<LoginResponse>>

    /**
     * 用户注册（统一注册接口）
     */
    @POST("users/register")
    suspend fun register(@Body request: UserRegisterRequest): Response<ApiResponse<LoginResponse>>

    /**
     * 发送注册短信验证码
     */
    @POST("users/send-register-sms-code")
    suspend fun sendRegisterSmsCode(@Body request: SendSmsCodeRequest): Response<ApiResponse<SendSmsCodeResponse>>

    /**
     * 绑定邮箱
     */
    @POST("users/bind-email")
    suspend fun bindEmail(@Body request: BindEmailRequest): Response<ApiResponse<BindEmailResponse>>

    /**
     * 发送忘记密码验证码
     */
    @POST("users/send-reset-password-code")
    suspend fun sendResetPasswordCode(@Body request: SendResetPasswordCodeRequest): Response<ApiResponse<SendSmsCodeResponse>>

    /**
     * 重置密码
     */
    @POST("users/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<ApiResponse<ResetPasswordResponse>>

    /**
     * 获取用户信息
     */
    @GET("users/profile")
    suspend fun getUserProfile(): Response<ApiResponse<UserProfileResponse>>

    /**
     * 获取用户头像路径（轻量级接口，只返回头像URL）
     */
    @GET("users/{id}/avatar")
    suspend fun getUserAvatar(@retrofit2.http.Path("id") id: Long): Response<ApiResponse<Map<String, String?>>>

    /**
     * 通过用户ID获取用户详情（查看他人页面）
     */
    @GET("users/{id}")
    suspend fun getUserById(@retrofit2.http.Path("id") id: Long): Response<ApiResponse<UserProfileResponse>>

    /**
     * 搜索用户（按关键词模糊搜索），支持分页
     */
    @GET("users/search")
    suspend fun searchUsers(
        @Query("keyword") keyword: String,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Response<ApiResponse<List<SearchUserInfo>>>

    /**
     * 获取黑名单列表
     */
    @GET("users/blacklist")
    suspend fun getBlacklist(): Response<ApiResponse<List<SearchUserInfo>>>

    /**
     * 搜索黑名单用户
     */
    @GET("users/blacklist/search")
    suspend fun searchBlacklist(
        @Query("keyword") keyword: String
    ): Response<ApiResponse<List<SearchUserInfo>>>

    /**
     * 从黑名单移除用户
     */
    @DELETE("users/blacklist/{blockedUserId}")
    suspend fun removeFromBlacklist(
        @Path("blockedUserId") blockedUserId: Long
    ): Response<ApiResponse<Any>>

    /**
     * 关注 / 取消关注用户
     */
    @POST("users/{id}/follow")
    suspend fun followUser(@retrofit2.http.Path("id") id: Long, @Body request: FollowRequest): Response<ApiResponse<Any>>

    /**
     * 更新用户信息
     */
    @PUT("users/profile")
    suspend fun updateProfile(@Body request: UserUpdateRequest): Response<ApiResponse<UserProfileResponse>>

    /**
     * 上传用户头像（multipart/form-data）
     */
    @Multipart
    @POST("users/profile/avatar")
    suspend fun uploadAvatar(@Part avatar: MultipartBody.Part): Response<ApiResponse<UserProfileResponse>>

    /**
     * 上传用户背景封面（multipart/form-data）
     */
    @Multipart
    @POST("users/profile/background-cover")
    suspend fun uploadBackgroundCover(@Part backgroundCover: MultipartBody.Part): Response<ApiResponse<UserProfileResponse>>

    /**
     * 删除用户背景封面
     */
    @DELETE("users/profile/background-cover")
    suspend fun deleteBackgroundCover(): Response<ApiResponse<UserProfileResponse>>

    /**
     * 确认商家登录（调用merchant backend API）
     */
    @POST("api/auth/confirm-qr-login")
    suspend fun confirmMerchantLogin(@Body request: MerchantLoginRequest): Response<Map<String, Any>>

    /**
     * 获取收货地址列表
     */
    @GET("users/addresses")
    suspend fun getAddresses(): Response<ApiResponse<List<AddressResponse>>>

    /**
     * 获取收货地址详情
     */
    @GET("users/addresses/{addressId}")
    suspend fun getAddress(@retrofit2.http.Path("addressId") addressId: Long): Response<ApiResponse<AddressResponse>>

    /**
     * 添加收货地址
     */
    @POST("users/addresses")
    suspend fun addAddress(@Body request: AddressRequest): Response<ApiResponse<AddressResponse>>

    /**
     * 更新收货地址
     */
    @PUT("users/addresses/{addressId}")
    suspend fun updateAddress(
        @retrofit2.http.Path("addressId") addressId: Long,
        @Body request: AddressRequest
    ): Response<ApiResponse<AddressResponse>>

    /**
     * 删除收货地址
     */
    @DELETE("users/addresses/{addressId}")
    suspend fun deleteAddress(@retrofit2.http.Path("addressId") addressId: Long): Response<ApiResponse<Any>>

    /**
     * 设置默认收货地址
     */
    @PUT("users/addresses/{addressId}/default")
    suspend fun setDefaultAddress(@retrofit2.http.Path("addressId") addressId: Long): Response<ApiResponse<AddressResponse>>

    /**
     * 获取敏感词列表
     */
    @GET("sensitive-words")
    suspend fun getSensitiveWords(): Response<ApiResponse<List<String>>>

    /**
     * 获取好友列表（关注+互关+黑名单）
     */
    @GET("users/friends")
    suspend fun getFriends(): Response<ApiResponse<FriendsResponse>>

    /**
     * 通过手机号找回账号
     */
    @POST("users/account-recovery/by-phone")
    suspend fun recoverAccountByPhone(@Body request: AccountRecoveryRequest): Response<ApiResponse<AccountRecoveryResponse>>

    /**
     * 通过邮箱找回账号
     */
    @POST("users/account-recovery/by-email")
    suspend fun recoverAccountByEmail(@Body request: AccountRecoveryRequest): Response<ApiResponse<AccountRecoveryResponse>>

    /**
     * 检查手机号是否存在（用于账号找回）
     */
    @POST("users/check-phone")
    suspend fun checkPhoneExists(@Body request: CheckPhoneExistsRequest): Response<ApiResponse<Boolean>>

    /**
     * 检查邮箱是否存在（用于账号找回）
     */
    @POST("users/check-email")
    suspend fun checkEmailExists(@Body request: CheckEmailExistsRequest): Response<ApiResponse<Boolean>>
}

/**
 * API基础响应结构
 */
data class ApiResponse<T>(
    val code: Int,
    val message: String,
    val data: T?,
    val timestamp: Long
)

/**
 * 发送短信验证码请求
 */
data class SendSmsCodeRequest(
    val phone: String
)

/**
 * 发送短信验证码响应
 */
data class SendSmsCodeResponse(
    val success: Boolean,
    val message: String,
    val codeId: String?
)

/**
 * 短信验证码登录请求
 */
data class SmsLoginRequest(
    val phone: String,
    val verificationCode: String
)

/**
 * 登录响应
 */
data class LoginResponse(
    val userId: Long,
    val username: String,
    val nickname: String?,
    val token: String,
    val refreshToken: String,
    val expiresIn: Long,
    val status: Int = 1  // 用户状态：0-禁用，1-正常，2-待审核
)

/**
 * 用户名密码登录请求
 */
data class UsernameLoginRequest(
    val username: String,
    val password: String
)

/**
 * 邮箱登录请求
 */
data class EmailLoginRequest(
    val email: String,
    val password: String
)

/**
 * 用户注册请求（统一注册接口）
 */
data class UserRegisterRequest(
    val username: String,
    val password: String,
    val email: String? = null,
    val phone: String,
    val nickname: String? = null
)

/**
 * 用户名密码注册请求
 */
data class UsernameRegisterRequest(
    val username: String,
    val password: String,
    val email: String? = null
)

/**
 * 手机号验证码注册请求
 */
data class PhoneRegisterRequest(
    val phone: String,
    val verificationCode: String,
    val password: String,
    val email: String? = null
)

/**
 * 注册响应
 */
data class RegisterResponse(
    val userId: Long,
    val username: String,
    val token: String,
    val refreshToken: String,
    val expiresIn: Long
)

/**
 * 绑定邮箱请求
 */
data class BindEmailRequest(
    val email: String,
    val verificationCode: String
)

/**
 * 绑定邮箱响应
 */
data class BindEmailResponse(
    val success: Boolean,
    val message: String
)

/**
 * 发送重置密码验证码请求
 */
data class SendResetPasswordCodeRequest(
    val email: String
)

/**
 * 重置密码请求
 */
data class ResetPasswordRequest(
    val email: String,
    val verificationCode: String,
    val newPassword: String
)

/**
 * 重置密码响应
 */
data class ResetPasswordResponse(
    val success: Boolean,
    val message: String
)

/**
 * 用户信息响应
 */
data class UserProfileResponse(
    val userId: Long,
    val username: String,
    val nickname: String?,
    val location: String?,
    val avatar: String?,
    val backgroundCover: String?,
    val gender: Int,
    val birthday: String?,
    val showBirthday: Boolean = true,
    val signature: String?,
    val followCount: Long,
    val followerCount: Long,
    val videoCount: Long,
    val likeCount: Long,
    val mutualFollowCount: Long = 0L,
    val isFollowed: Boolean = false,
    val createdAt: String
)

/**
 * 关注动作请求
 */
data class FollowRequest(
    val action: String
)

/**
 * 搜索结果项的简化 DTO（服务端返回的 UserInfoResponse 字段在此处映射需要的子集）
 */
data class SearchUserInfo(
    val userId: Long,
    val username: String,
    val nickname: String?,
    val avatar: String?,
    val signature: String?,
    val followCount: Long,
    val followerCount: Long,
    val isFollowed: Boolean = false
)

/**
 * 用户更新请求（用于编辑个人信息）
 */
data class UserUpdateRequest(
    val nickname: String? = null,
    val username: String? = null,
    val avatar: String? = null,
    val backgroundCover: String? = null,
    val gender: Int? = null,
    val birthday: String? = null,
    val showBirthday: Boolean? = null,
    val signature: String? = null,
    // 添加 location 字段以支持更新所在地 - 没有默认值确保字段总是被序列化
    val location: String? = null
)

/**
 * 商家登录确认请求
 */
data class MerchantLoginRequest(
    val sessionId: String,
    val token: String
)

/**
 * 收货地址请求
 */
data class AddressRequest(
    val recipient: String,
    val phone: String,
    val province: String? = null,
    val city: String? = null,
    val district: String? = null,
    val address: String,
    val postalCode: String? = null,
    val isDefault: Boolean = false
)

/**
 * 收货地址响应
 */
data class AddressResponse(
    val id: Long,
    val userId: Long,
    val recipient: String,
    val phone: String,
    val province: String?,
    val city: String?,
    val district: String?,
    val address: String?,      // 详细地址（不包含省市区）
    val fullAddress: String,   // 完整地址（省市区+详细地址）
    val postalCode: String?,
    val isDefault: Boolean,
    val createdAt: String,
    val updatedAt: String
)

/**
 * 好友列表项
 */
data class FriendDto(
    val userId: Long,
    val username: String,
    val nickname: String?,
    val avatar: String?,
    val isBlocked: Boolean = false,
    val isMutual: Boolean = false
)

/**
 * 好友列表响应
 */
data class FriendsResponse(
    val friends: List<FriendDto>,
    val total: Int,
    val blockedCount: Int
)

/**
 * 账号找回请求
 */
data class AccountRecoveryRequest(
    val phone: String? = null,
    val email: String? = null,
    val verificationCode: String,
    val newPassword: String
)

/**
 * 账号找回响应
 */
data class AccountRecoveryResponse(
    val username: String,
    val message: String
)

/**
 * 检查手机号是否存在请求
 */
data class CheckPhoneExistsRequest(
    val phone: String
)

/**
 * 检查邮箱是否存在请求
 */
data class CheckEmailExistsRequest(
    val email: String
)
