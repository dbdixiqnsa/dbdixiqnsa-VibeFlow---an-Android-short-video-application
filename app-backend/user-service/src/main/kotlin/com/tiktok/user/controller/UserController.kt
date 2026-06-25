package com.tiktok.user.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.user.dto.*
import com.tiktok.user.service.SmsVerificationService
import com.tiktok.user.service.IUserService
import com.tiktok.user.service.OssService
import org.springframework.web.multipart.MultipartFile
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import javax.validation.Valid
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*

/**
 * 用户控制器
 */
@Tag(name = "用户管理", description = "用户注册、登录、信息管理等接口")
@RestController
@RequestMapping("/users")
class UserController(
    private val userService: IUserService,
    private val smsVerificationService: SmsVerificationService,
    private val ossService: OssService
) {

    private val logger = LoggerFactory.getLogger(UserController::class.java)

    /**
     * 用户注册（统一注册接口）
     */
    @Operation(summary = "用户注册", description = "创建新用户账号：用户名+密码+手机号，邮箱可选")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    fun register(@Valid @RequestBody request: UserRegisterRequest): ApiResponse<LoginResponse> {
        logger.info("User registration request: username=${request.username}, phone=${request.phone}")
        val loginResponse = userService.register(request)
        return ApiResponse.success(loginResponse, "注册成功")
    }

    /**
     * 用户登录
     */
    @Operation(summary = "用户登录", description = "用户账号登录")
    @PostMapping("/login")
    fun login(@Valid @RequestBody request: UserLoginRequest): ApiResponse<LoginResponse> {
        logger.info("User login request: username=${request.username}")
        val loginResponse = userService.login(request)
        return ApiResponse.success(loginResponse, "登录成功")
    }

    /**
     * 用户名密码登录
     */
    @Operation(summary = "用户名密码登录", description = "使用用户名和密码进行登录")
    @PostMapping("/username-login")
    fun usernameLogin(@Valid @RequestBody request: UsernameLoginRequest): ApiResponse<LoginResponse> {
        logger.info("Username login request: username=${request.username}")
        val loginResponse = userService.loginByUsername(request)
        return ApiResponse.success(loginResponse, "登录成功")
    }

    /**
     * 邮箱登录
     */
    @Operation(summary = "邮箱登录", description = "使用邮箱和密码进行登录")
    @PostMapping("/email-login")
    fun emailLogin(@Valid @RequestBody request: EmailLoginRequest): ApiResponse<LoginResponse> {
        logger.info("Email login request: email=${request.email}")
        val loginResponse = userService.loginByEmail(request)
        return ApiResponse.success(loginResponse, "登录成功")
    }

    /**
     * 获取当前用户信息
     */
    @Operation(summary = "获取用户信息", description = "获取当前登录用户的信息")
    @GetMapping("/profile")
    fun getProfile(@RequestAttribute("userId") userId: Long): ApiResponse<UserInfoResponse> {
        val userInfo = userService.getUserInfo(userId)
        return ApiResponse.success(userInfo)
    }

    /**
     * 更新用户信息
     */
    @Operation(summary = "更新用户信息", description = "更新当前用户的个人信息")
    @PutMapping("/profile")
    fun updateProfile(
        @RequestAttribute("userId") userId: Long,
        @Valid @RequestBody request: UserUpdateRequest
    ): ApiResponse<UserInfoResponse> {
        logger.info("User profile update request: userId=$userId, showBirthday=${request.showBirthday}, birthday=${request.birthday}")
        val userInfo = userService.updateUserInfo(userId, request)
        return ApiResponse.success(userInfo, "更新成功")
    }

    /**
     * 上传用户头像（multipart/form-data）
     */
    @Operation(summary = "上传用户头像", description = "上传用户头像并保存到 OSS，返回更新后的用户信息")
    @PostMapping("/profile/avatar")
    fun uploadAvatar(
        @RequestAttribute("userId") userId: Long,
        @RequestParam("avatar") avatar: MultipartFile
    ): ApiResponse<UserInfoResponse> {
        logger.info("Upload avatar request: userId=$userId, originalFilename=${avatar.originalFilename}")
        // 获取当前用户信息以便删除旧头像（如果存在）
        val currentUser = userService.getUserInfo(userId)
        val oldAvatarUrl = currentUser.avatar
        val avatarUrl = ossService.uploadAvatar(avatar, userId, oldAvatarUrl)
        // 调用已有的更新接口逻辑保存 avatar 字段
        val request = UserUpdateRequest(avatar = avatarUrl)
        val userInfo = userService.updateUserInfo(userId, request)
        return ApiResponse.success(userInfo, "头像上传成功")
    }

    /**
     * 上传用户背景封面（multipart/form-data）
     */
    @Operation(summary = "上传用户背景封面", description = "上传用户背景封面并保存到 OSS，返回更新后的用户信息")
    @PostMapping("/profile/background-cover")
    fun uploadBackgroundCover(
        @RequestAttribute("userId") userId: Long,
        @RequestParam("backgroundCover") backgroundCover: MultipartFile
    ): ApiResponse<UserInfoResponse> {
        logger.info("Upload background cover request: userId=$userId, originalFilename=${backgroundCover.originalFilename}")
        // 获取当前用户信息以便删除旧封面（如果存在）
        val currentUser = userService.getUserInfo(userId)
        val oldCoverUrl = currentUser.backgroundCover
        val coverUrl = ossService.uploadBackgroundCover(backgroundCover, userId, oldCoverUrl)
        // 调用已有的更新接口逻辑保存 backgroundCover 字段
        val request = UserUpdateRequest(backgroundCover = coverUrl)
        val userInfo = userService.updateUserInfo(userId, request)
        return ApiResponse.success(userInfo, "背景封面上传成功")
    }

    /**
     * 删除用户背景封面
     */
    @Operation(summary = "删除用户背景封面", description = "删除用户背景封面并恢复默认背景")
    @DeleteMapping("/profile/background-cover")
    fun deleteBackgroundCover(@RequestAttribute("userId") userId: Long): ApiResponse<UserInfoResponse> {
        logger.info("Delete background cover request: userId=$userId")
        // 获取当前用户信息以便删除旧封面（如果存在）
        val currentUser = userService.getUserInfo(userId)
        val oldCoverUrl = currentUser.backgroundCover
        if (oldCoverUrl != null) {
            ossService.deleteBackgroundCover(oldCoverUrl)
        }
        // 调用更新接口逻辑清空 backgroundCover 字段
        val request = UserUpdateRequest(clearBackgroundCover = true)
        val userInfo = userService.updateUserInfo(userId, request)
        return ApiResponse.success(userInfo, "背景封面已恢复默认")
    }

    /**
     * 修改密码
     */
    @Operation(summary = "修改密码", description = "修改当前用户的登录密码")
    @PutMapping("/password")
    fun changePassword(
        @RequestAttribute("userId") userId: Long,
        @Valid @RequestBody request: ChangePasswordRequest
    ): ApiResponse<Any> {
        logger.info("Password change request: userId=$userId")
        userService.changePassword(userId, request)
        return ApiResponse.success(message = "密码修改成功")
    }

    /**
     * 获取用户头像路径
     */
    @Operation(summary = "获取用户头像路径", description = "获取指定用户的头像路径")
    @GetMapping("/{userId}/avatar")
    fun getUserAvatar(@Parameter(description = "用户ID") @PathVariable userId: Long): ApiResponse<Map<String, String?>> {
        val userInfo = userService.getUserInfoById(userId, null)
        return ApiResponse.success(mapOf("avatar" to userInfo.avatar))
    }

    /**
     * 获取其他用户信息
     */
    @Operation(summary = "获取其他用户信息", description = "获取指定用户的公开信息")
    @GetMapping("/{userId}")
    fun getUserInfo(
        @Parameter(description = "用户ID") @PathVariable userId: Long,
        @RequestAttribute("userId", required = false) currentUserId: Long?
    ): ApiResponse<UserInfoResponse> {
        val userInfo = userService.getUserInfoById(userId, currentUserId)
        return ApiResponse.success(userInfo)
    }

    /**
     * 用户登出
     */
    @Operation(summary = "用户登出", description = "清除用户登录状态")
    @PostMapping("/logout")
    fun logout(@RequestAttribute("userId") userId: Long): ApiResponse<Any> {
        logger.info("User logout request: userId=$userId")
        userService.logout(userId)
        return ApiResponse.success(message = "登出成功")
    }

    /**
     * 刷新Token
     */
    @Operation(summary = "刷新Token", description = "使用刷新令牌获取新的访问令牌")
    @PostMapping("/refresh")
    fun refreshToken(@Valid @RequestBody request: TokenRefreshRequest): ApiResponse<LoginResponse> {
        logger.info("Token refresh request")
        val loginResponse = userService.refreshToken(request)
        return ApiResponse.success(loginResponse, "Token刷新成功")
    }

    /**
     * 搜索用户
     */
    @Operation(summary = "搜索用户", description = "根据用户名或昵称搜索用户")
    @GetMapping("/search")
    fun searchUsers(
        @Parameter(description = "搜索关键词") @RequestParam keyword: String,
        @Parameter(description = "页码") @RequestParam(defaultValue = "0") page: Int,
        @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") pageSize: Int,
        @RequestAttribute("userId", required = false) currentUserId: Long?
    ): ApiResponse<List<UserInfoResponse>> {
        val users = userService.searchUsers(keyword, page, pageSize, currentUserId)
        return ApiResponse.success(users)
    }

    /**
     * 获取黑名单列表
     */
    @Operation(summary = "获取黑名单列表", description = "获取当前用户拉黑的用户列表")
    @GetMapping("/blacklist")
    fun getBlacklist(@RequestAttribute("userId") userId: Long): ApiResponse<List<UserInfoResponse>> {
        val blacklist = userService.getBlacklist(userId)
        return ApiResponse.success(blacklist)
    }

    /**
     * 搜索黑名单用户
     */
    @Operation(summary = "搜索黑名单用户", description = "在黑名单中搜索用户")
    @GetMapping("/blacklist/search")
    fun searchBlacklist(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "搜索关键词") @RequestParam keyword: String
    ): ApiResponse<List<UserInfoResponse>> {
        val blacklist = userService.searchBlacklist(userId, keyword)
        return ApiResponse.success(blacklist)
    }

    /**
     * 从黑名单移除用户
     */
    @Operation(summary = "从黑名单移除用户", description = "解除对指定用户的拉黑")
    @DeleteMapping("/blacklist/{blockedUserId}")
    fun removeFromBlacklist(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "被拉黑的用户ID") @PathVariable blockedUserId: Long
    ): ApiResponse<Unit> {
        userService.removeFromBlacklist(userId, blockedUserId)
        return ApiResponse.success(message = "已解除拉黑")
    }

    /**
     * 获取好友列表（关注+互关+黑名单）
     */
    @Operation(summary = "获取好友列表", description = "获取当前用户的好友列表，包含关注、互关和拉黑的好友")
    @GetMapping("/friends")
    fun getFriends(@RequestAttribute("userId") userId: Long): ApiResponse<FriendsResponse> {
        val friends = userService.getFriends(userId)
        return ApiResponse.success(friends)
    }

    /**
     * 发送短信验证码
     */
    @Operation(summary = "发送短信验证码", description = "模拟发送短信验证码（验证码由前端生成）")
    @PostMapping("/send-sms-code")
    fun sendSmsCode(@Valid @RequestBody request: SendSmsCodeRequest): ApiResponse<SendSmsCodeResponse> {
        logger.info("Mock sending SMS code to phone: ${request.phone}")
        // 由于验证码是前端模拟的，这里直接返回成功
        val response = SendSmsCodeResponse(
            success = true,
            message = "验证码发送成功",
            codeId = "mock-${System.currentTimeMillis()}"
        )
        return ApiResponse.success(response, "验证码发送成功")
    }

    /**
     * 检查手机号是否存在（用于账号找回）
     */
    @Operation(summary = "检查手机号是否存在", description = "验证手机号是否已注册")
    @PostMapping("/check-phone")
    fun checkPhoneExists(@Valid @RequestBody request: CheckPhoneExistsRequest): ApiResponse<Boolean> {
        logger.info("Checking phone exists: ${request.phone}")
        val exists = userService.isPhoneExists(request.phone)
        return ApiResponse.success(exists, if (exists) "手机号已注册" else "手机号未注册")
    }

    /**
     * 检查邮箱是否存在（用于账号找回）
     */
    @Operation(summary = "检查邮箱是否存在", description = "验证邮箱是否已注册")
    @PostMapping("/check-email")
    fun checkEmailExists(@Valid @RequestBody request: CheckEmailExistsRequest): ApiResponse<Boolean> {
        logger.info("Checking email exists: ${request.email}")
        val exists = userService.isEmailExists(request.email)
        return ApiResponse.success(exists, if (exists) "邮箱已注册" else "邮箱未注册")
    }

    /**
     * 短信验证码登录
     */
    @Operation(summary = "短信验证码登录", description = "使用手机号进行登录或注册（验证码由前端验证）")
    @PostMapping("/sms-login")
    fun smsLogin(@Valid @RequestBody request: SmsLoginRequest): ApiResponse<LoginResponse> {
        logger.info("SMS login attempt: phone=${request.phone}")

        // 直接执行登录，不验证验证码（前端已验证）
        val smsLoginResult = userService.smsLogin(request.phone)
        logger.info("SMS login successful: phone=${request.phone}")

        return ApiResponse.success(smsLoginResult.loginResponse, "登录成功")
    }

    /**
     * 生成测试token（仅用于开发测试）
     */
    @Operation(summary = "生成测试token", description = "生成一个有效的测试JWT token")
    @PostMapping("/test-token")
    fun generateTestToken(): ApiResponse<Any> {
        return try {
            val token = userService.generateTestToken(1L, "Lgy")
            ApiResponse.success(mapOf(
                "token" to token,
                "userId" to 1L,
                "username" to "Lgy",
                "expiresIn" to 86400
            ), "测试token生成成功")
        } catch (e: Exception) {
            ApiResponse.error(500, "生成测试token失败: ${e.message}")
        }
    }

    /**
     * JWT测试端点 - 验证token有效性
     */
    @Operation(summary = "JWT测试", description = "验证JWT token的有效性")
    @GetMapping("/jwt-test")
    fun jwtTest(@RequestHeader("Authorization", required = false) authorization: String?): ApiResponse<Any> {
        if (authorization.isNullOrBlank() || !authorization.startsWith("Bearer ")) {
            return ApiResponse.unauthorized("缺少有效的Authorization头")
        }

        val token = authorization.substringAfter("Bearer ").trim()
        return try {
            val userId = userService.getUserIdFromToken(token)
            val userInfo = userService.getUserInfo(userId)
            ApiResponse.success(mapOf(
                "userId" to userId,
                "username" to userInfo.username,
                "tokenValid" to true,
                "message" to "JWT token验证成功"
            ), "验证成功")
        } catch (e: Exception) {
            ApiResponse.error(500, "JWT token验证失败: ${e.message}")
        }
    }

    /**
     * 通过手机号找回账号（获取账号和密码）
     */
    @Operation(summary = "通过手机号找回账号", description = "验证手机号验证码后返回账号并重置密码")
    @PostMapping("/account-recovery/by-phone")
    fun recoverAccountByPhone(@Valid @RequestBody request: AccountRecoveryByPhoneRequest): ApiResponse<AccountRecoveryResponse> {
        logger.info("Account recovery by phone: ${request.phone}")
        val result = userService.recoverAccountByPhone(request.phone, request.verificationCode, request.newPassword)
        return ApiResponse.success(result, "密码重置成功")
    }

    /**
     * 通过邮箱找回账号（获取账号和密码）
     */
    @Operation(summary = "通过邮箱找回账号", description = "验证邮箱验证码后返回账号并重置密码")
    @PostMapping("/account-recovery/by-email")
    fun recoverAccountByEmail(@Valid @RequestBody request: AccountRecoveryByEmailRequest): ApiResponse<AccountRecoveryResponse> {
        logger.info("Account recovery by email: ${request.email}")
        val result = userService.recoverAccountByEmail(request.email, request.verificationCode, request.newPassword)
        return ApiResponse.success(result, "密码重置成功")
    }
}
