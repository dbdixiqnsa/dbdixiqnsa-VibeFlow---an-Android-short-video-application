package com.tiktok.user.dto

import com.fasterxml.jackson.annotation.JsonInclude
import javax.validation.constraints.Email
import javax.validation.constraints.NotBlank
import javax.validation.constraints.Pattern
import javax.validation.constraints.Size
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 用户名密码注册请求DTO
 */
data class UsernameRegisterRequest(
    @field:NotBlank(message = "用户名不能为空")
    @field:Size(min = 3, max = 12, message = "用户名长度必须在3-12个字符之间")
    val username: String,

    @field:NotBlank(message = "密码不能为空")
    @field:Size(min = 6, max = 12, message = "密码长度必须在6-12个字符之间")
    val password: String,

    @field:Email(message = "邮箱格式不正确")
    val email: String? = null
)

/**
 * 手机号验证码注册请求DTO
 */
data class PhoneRegisterRequest(
    @field:NotBlank(message = "手机号不能为空")
    @field:Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确")
    val phone: String,

    @field:NotBlank(message = "验证码不能为空")
    @field:Size(min = 4, max = 6, message = "验证码长度必须在4-6位之间")
    val verificationCode: String,

    @field:NotBlank(message = "密码不能为空")
    @field:Size(min = 6, max = 12, message = "密码长度必须在6-12个字符之间")
    val password: String,

    @field:Email(message = "邮箱格式不正确")
    val email: String? = null
)

/**
 * 用户注册请求DTO（统一注册接口）
 */
data class UserRegisterRequest(
    @field:NotBlank(message = "用户名不能为空")
    @field:Size(min = 3, max = 12, message = "用户名长度必须在3-12个字符之间")
    val username: String,

    @field:NotBlank(message = "密码不能为空")
    @field:Size(min = 6, max = 12, message = "密码长度必须在6-12个字符之间")
    val password: String,

    @field:Email(message = "邮箱格式不正确")
    val email: String? = null,

    @field:NotBlank(message = "手机号不能为空")
    @field:Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确")
    val phone: String,

    val nickname: String? = null
)

/**
 * 用户登录请求DTO
 */
data class UserLoginRequest(
    @field:NotBlank(message = "用户名不能为空")
    val username: String,

    @field:NotBlank(message = "密码不能为空")
    val password: String
)

/**
 * 用户信息响应DTO
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class UserInfoResponse(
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
 * 用户更新请求DTO
 */
data class UserUpdateRequest(
    val nickname: String? = null,
    val username: String? = null,
    val avatar: String? = null,
    val backgroundCover: String? = null,
    val gender: Int? = null,
    val birthday: LocalDate? = null,
    val showBirthday: Boolean? = null,
    val signature: String? = null,
    val location: String? = null,
    val clearBackgroundCover: Boolean = false
)

/**
 * 修改密码请求DTO
 */
data class ChangePasswordRequest(
    @field:NotBlank(message = "原密码不能为空")
    val oldPassword: String,

    @field:NotBlank(message = "新密码不能为空")
    @field:Size(min = 6, max = 12, message = "密码长度必须在6-12个字符之间")
    val newPassword: String
)

/**
 * 用户设置DTO
 */
data class UserSettingsDto(
    val privacy: PrivacySettings,
    val notification: NotificationSettings
)

data class PrivacySettings(
    val profileVisibility: Int = 0, // 0-公开，1-仅好友，2-私密
    val videoVisibility: Int = 0,   // 0-公开，1-仅好友，2-私密
    val commentVisibility: Int = 0  // 0-所有人，1-仅好友，2-关闭
)

data class NotificationSettings(
    val likeNotification: Boolean = true,
    val commentNotification: Boolean = true,
    val followNotification: Boolean = true,
    val messageNotification: Boolean = true
)

/**
 * 登录响应DTO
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
 * Token刷新请求DTO
 */
data class TokenRefreshRequest(
    @field:NotBlank(message = "刷新令牌不能为空")
    val refreshToken: String
)

/**
 * 发送短信验证码请求DTO
 */
data class SendSmsCodeRequest(
    @field:NotBlank(message = "手机号不能为空")
    @field:Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确")
    val phone: String
)

/**
 * 发送短信验证码响应DTO
 */
data class SendSmsCodeResponse(
    val success: Boolean,
    val message: String,
    val codeId: String? = null // 验证码ID，用于后续验证
)

/**
 * 检查手机号是否存在请求DTO
 */
data class CheckPhoneExistsRequest(
    @field:NotBlank(message = "手机号不能为空")
    @field:Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确")
    val phone: String
)

/**
 * 检查邮箱是否存在请求DTO
 */
data class CheckEmailExistsRequest(
    @field:Email(message = "邮箱格式不正确")
    @field:NotBlank(message = "邮箱不能为空")
    val email: String
)

/**
 * 短信验证码登录请求DTO
 */
data class SmsLoginRequest(
    @field:NotBlank(message = "手机号不能为空")
    @field:Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确")
    val phone: String,

    @field:NotBlank(message = "验证码不能为空")
    @field:Size(min = 4, max = 6, message = "验证码长度必须在4-6位之间")
    val verificationCode: String
)

/**
 * 用户名密码登录请求DTO
 */
data class UsernameLoginRequest(
    @field:NotBlank(message = "用户名不能为空")
    @field:Size(min = 3, max = 12, message = "用户名长度必须在3-12个字符之间")
    val username: String,

    @field:NotBlank(message = "密码不能为空")
    @field:Size(min = 6, max = 12, message = "密码长度必须在6-12个字符之间")
    val password: String
)

/**
 * 邮箱登录请求DTO
 */
data class EmailLoginRequest(
    @field:Email(message = "邮箱格式不正确")
    @field:NotBlank(message = "邮箱不能为空")
    val email: String,

    @field:NotBlank(message = "密码不能为空")
    @field:Size(min = 6, max = 12, message = "密码长度必须在6-12个字符之间")
    val password: String
)

/**
 * 短信登录响应（包含是否新注册标志）
 */
data class SmsLoginResult(
    val loginResponse: LoginResponse,
    val isNewUser: Boolean
)

/**
 * 添加收货地址请求DTO
 */
data class AddressRequest(
    @field:NotBlank(message = "收件人不能为空")
    val recipient: String,

    @field:NotBlank(message = "联系电话不能为空")
    @field:Pattern(regexp = "^1\\d{10}$|^[0-9-]+$", message = "手机号格式不正确")
    val phone: String,

    val province: String? = null,

    val city: String? = null,

    val district: String? = null,

    @field:NotBlank(message = "详细地址不能为空")
    val address: String,

    val postalCode: String? = null,

    val isDefault: Boolean = false
)

/**
 * 收货地址响应DTO
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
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
 * 账号找回请求DTO（通过手机号）
 */
data class AccountRecoveryByPhoneRequest(
    @field:NotBlank(message = "手机号不能为空")
    @field:Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确")
    val phone: String,

    @field:NotBlank(message = "验证码不能为空")
    @field:Size(min = 4, max = 6, message = "验证码长度必须在4-6位之间")
    val verificationCode: String,

    @field:NotBlank(message = "新密码不能为空")
    @field:Size(min = 6, max = 12, message = "密码长度必须在6-12个字符之间")
    val newPassword: String
)

/**
 * 账号找回请求DTO（通过邮箱）
 */
data class AccountRecoveryByEmailRequest(
    @field:Email(message = "邮箱格式不正确")
    @field:NotBlank(message = "邮箱不能为空")
    val email: String,

    @field:NotBlank(message = "验证码不能为空")
    @field:Size(min = 4, max = 6, message = "验证码长度必须在4-6位之间")
    val verificationCode: String,

    @field:NotBlank(message = "新密码不能为空")
    @field:Size(min = 6, max = 12, message = "密码长度必须在6-12个字符之间")
    val newPassword: String
)

/**
 * 账号找回响应DTO
 */
data class AccountRecoveryResponse(
    val username: String,
    val message: String
)