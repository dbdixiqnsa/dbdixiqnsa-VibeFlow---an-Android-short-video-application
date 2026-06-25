package com.tiktok.user.service

import com.tiktok.common.exception.*
import com.tiktok.common.exception.UsernameExistsException
import com.tiktok.common.exception.EmailExistsException
import com.tiktok.common.exception.PhoneExistsException
import com.tiktok.common.exception.SensitiveWordException
import com.tiktok.user.dto.*
import com.tiktok.common.util.JwtUtils
import com.tiktok.user.dto.*
import com.tiktok.user.entity.User
import com.tiktok.user.repository.UserRepository
import com.tiktok.user.repository.BlacklistRepository
import com.tiktok.user.feign.InteractFeignClient
import com.tiktok.user.feign.ChatFeignClient
import com.tiktok.user.repository.ProcessedEventRepository
import com.tiktok.user.entity.ProcessedEvent
import com.tiktok.user.service.ISensitiveWordService
import org.slf4j.LoggerFactory
import org.springframework.cache.annotation.CacheEvict
import org.springframework.cache.annotation.Cacheable
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

/**
 * 用户服务接口
 */
interface IUserService {
    // 用户注册相关
    fun register(request: UserRegisterRequest): LoginResponse
    fun smsLogin(phone: String): SmsLoginResult

    // 用户认证相关
    fun login(request: UserLoginRequest): LoginResponse
    fun loginByUsername(request: UsernameLoginRequest): LoginResponse
    fun loginByEmail(request: EmailLoginRequest): LoginResponse
    fun refreshToken(request: TokenRefreshRequest): LoginResponse
    fun logout(userId: Long)
    fun validateToken(token: String): Boolean
    fun getUserIdFromToken(token: String): Long
    fun generateTestToken(userId: Long, username: String): String

    // 用户信息相关
    fun getUserInfo(userId: Long): UserInfoResponse
    fun getUserInfoById(userId: Long, currentUserId: Long?): UserInfoResponse
    fun updateUserInfo(userId: Long, request: UserUpdateRequest): UserInfoResponse
    fun changePassword(userId: Long, request: ChangePasswordRequest)
    fun getMutualFollowCount(userId: Long): Long

    // 用户统计相关
    fun incrementFollowCount(userId: Long, eventId: String? = null)
    fun incrementFollowerCount(userId: Long, eventId: String? = null)
    fun decrementFollowCount(userId: Long, eventId: String? = null)
    fun decrementFollowerCount(userId: Long, eventId: String? = null)
    fun incrementVideoCount(userId: Long)
    fun decrementVideoCount(userId: Long)
    fun incrementLikeCount(userId: Long)
    fun decrementLikeCount(userId: Long)
    fun decrementLikeCountBy(userId: Long, count: Long)

    // 搜索相关
    fun searchUsers(keyword: String, page: Int = 0, pageSize: Int = 10, currentUserId: Long? = null): List<UserInfoResponse>

    // 黑名单相关
    fun getBlacklist(userId: Long): List<UserInfoResponse>
    fun searchBlacklist(userId: Long, keyword: String): List<UserInfoResponse>
    fun removeFromBlacklist(userId: Long, blockedUserId: Long)

    // 好友相关
    fun getFriends(userId: Long): FriendsResponse

    // 账号找回相关
    fun recoverAccountByPhone(phone: String, verificationCode: String, newPassword: String): AccountRecoveryResponse
    fun recoverAccountByEmail(email: String, verificationCode: String, newPassword: String): AccountRecoveryResponse

    // 检查手机号/邮箱是否存在
    fun isPhoneExists(phone: String): Boolean
    fun isEmailExists(email: String): Boolean

    // 用户状态检查相关
    fun findById(userId: Long): User?
}

/**
 * 用户服务类
 */
@Service
open class UserService(
    private val userRepository: UserRepository,
    private val interactFeignClient: InteractFeignClient,
    private val chatFeignClient: ChatFeignClient,
    private val processedEventRepository: ProcessedEventRepository,
    private val passwordEncoder: PasswordEncoder,
    private val jwtUtils: JwtUtils,
    private val sensitiveWordService: ISensitiveWordService,
    private val blacklistRepository: BlacklistRepository
) : IUserService {

    // 从配置读取内部 token，用于调用 interact-service 的内部接口
    @org.springframework.beans.factory.annotation.Value("\${internal.api.token:}")
    private lateinit var internalApiToken: String

    companion object {
        private val logger = LoggerFactory.getLogger(UserService::class.java)
    }

    init {
        logger.info("UserService initialized with dependencies: userRepository=$userRepository, passwordEncoder=$passwordEncoder, jwtUtils=$jwtUtils")
    }

    /**
     * 用户注册（统一注册接口：用户名+密码+手机号，邮箱可选）
     */
    @Transactional
    override fun register(request: UserRegisterRequest): LoginResponse {
        logger.info("User registration attempt: username=${request.username}, phone=${request.phone}, email=${request.email}")

        // 检查用户名是否已存在
        if (userRepository.existsByUsername(request.username)) {
            throw UsernameExistsException("用户名 '${request.username}' 已存在，请选择其他用户名")
        }

        // 检查邮箱是否已存在（如果提供了邮箱）
        if (request.email != null && userRepository.existsByEmail(request.email)) {
            throw EmailExistsException("邮箱 '${request.email}' 已被注册，请使用其他邮箱")
        }

        // 检查手机号是否已存在
        if (userRepository.existsByPhone(request.phone)) {
            throw PhoneExistsException("手机号 '${request.phone}' 已被注册，请使用其他手机号")
        }

        // 直接使用邮箱值（可以为null）
        val defaultEmail = request.email

        // 创建用户
        val user = User(
            username = request.username,
            password = passwordEncoder.encode(request.password),
            email = defaultEmail,
            phone = request.phone,
            nickname = request.nickname ?: "用户${request.phone.substring(request.phone.length - 4)}",
            status = 1,
            followCount = 0,
            followerCount = 0,
            videoCount = 0,
            likeCount = 0
        )

        val savedUser = userRepository.save(user)
        logger.info("User registered successfully: userId=${savedUser.id}, username=${savedUser.username}")

        // 生成Token并返回登录响应
        val token = jwtUtils.generateToken(savedUser.id, savedUser.username)
        val refreshToken = jwtUtils.generateRefreshToken(savedUser.id, savedUser.username)
        val expiresIn = jwtUtils.getRemainingTime(token)

        return LoginResponse(
            userId = savedUser.id,
            username = savedUser.username,
            nickname = savedUser.nickname,
            token = token,
            refreshToken = refreshToken,
            expiresIn = expiresIn,
            status = savedUser.status
        )
    }



    /**
     * 短信验证码登录
     */
    @Transactional
    override fun smsLogin(phone: String): SmsLoginResult {
        logger.info("SMS login attempt: phone=$phone")

        // 根据手机号查找用户
        val user = userRepository.findByPhone(phone).orElse(null)

        // 如果用户不存在，抛出统一的认证异常
        if (user == null) {
            logger.info("User not found: phone=$phone")
            throw AuthenticationException("账号或密码错误")
        }

        // 检查用户状态
        if (!user.isActive()) {
            throw AuthenticationException("账号已被禁用")
        }

        // 生成Token
        val token = jwtUtils.generateToken(user.id, user.username)
        val refreshToken = jwtUtils.generateRefreshToken(user.id, user.username)
        val expiresIn = jwtUtils.getRemainingTime(token)

        logger.info("SMS login successful: userId=${user.id}, phone=$phone")

        val loginResponse = LoginResponse(
            userId = user.id,
            username = user.username,
            nickname = user.nickname,
            token = token,
            refreshToken = refreshToken,
            expiresIn = expiresIn,
            status = user.status
        )

        return SmsLoginResult(loginResponse, false)
    }

    /**
     * 用户登录
     */
    override fun login(request: UserLoginRequest): LoginResponse {
        logger.info("User login attempt: username=${request.username}")

        // 查找用户
        val user = userRepository.findByUsernameOrEmail(request.username)
            .orElseThrow { UserNotFoundException("用户不存在") }

        // 检查用户状态
        if (!user.isActive()) {
            throw AuthenticationException("账号已被禁用")
        }

        // 验证密码
        if (!passwordEncoder.matches(request.password, user.password)) {
            throw PasswordErrorException("密码错误")
        }

        // 生成Token
        val token = jwtUtils.generateToken(user.id, user.username)
        val refreshToken = jwtUtils.generateRefreshToken(user.id, user.username)
        val expiresIn = jwtUtils.getRemainingTime(token)

        logger.info("User logged in successfully: userId=${user.id}, username=${user.username}")

        return LoginResponse(
            userId = user.id,
            username = user.username,
            nickname = user.nickname,
            token = token,
            refreshToken = refreshToken,
            expiresIn = expiresIn,
            status = user.status
        )
    }

    /**
     * 用户名密码登录
     */
    override fun loginByUsername(request: UsernameLoginRequest): LoginResponse {
        logger.info("Username login attempt: username=${request.username}")

        // 查找用户（仅通过用户名）
        val user = userRepository.findByUsername(request.username).orElse(null)

        // 验证用户存在且密码正确
        if (user == null || !passwordEncoder.matches(request.password, user.password)) {
            throw AuthenticationException("账号或密码错误")
        }

        // 检查用户状态
        if (!user.isActive()) {
            throw AuthenticationException("账号已被禁用")
        }

        // 生成Token
        val token = jwtUtils.generateToken(user.id, user.username)
        val refreshToken = jwtUtils.generateRefreshToken(user.id, user.username)
        val expiresIn = jwtUtils.getRemainingTime(token)

        logger.info("Username login successful: userId=${user.id}, username=${user.username}")

        return LoginResponse(
            userId = user.id,
            username = user.username,
            nickname = user.nickname,
            token = token,
            refreshToken = refreshToken,
            expiresIn = expiresIn,
            status = user.status
        )
    }

    /**
     * 邮箱登录
     */
    override fun loginByEmail(request: EmailLoginRequest): LoginResponse {
        logger.info("Email login attempt: email=${request.email}")

        // 查找用户（仅通过邮箱）
        val user = userRepository.findByEmail(request.email).orElse(null)

        // 验证用户存在且密码正确
        if (user == null || !passwordEncoder.matches(request.password, user.password)) {
            throw AuthenticationException("账号或密码错误")
        }

        // 检查用户状态
        if (!user.isActive()) {
            throw AuthenticationException("账号已被禁用")
        }

        // 生成Token
        val token = jwtUtils.generateToken(user.id, user.username)
        val refreshToken = jwtUtils.generateRefreshToken(user.id, user.username)
        val expiresIn = jwtUtils.getRemainingTime(token)

        logger.info("Email login successful: userId=${user.id}, email=${request.email}")

        return LoginResponse(
            userId = user.id,
            username = user.username,
            nickname = user.nickname,
            token = token,
            refreshToken = refreshToken,
            expiresIn = expiresIn,
            status = user.status
        )
    }

    /**
     * 获取用户信息
     */
    @Cacheable(value = ["userInfo"], key = "#userId")
    override fun getUserInfo(userId: Long): UserInfoResponse {
        val user = userRepository.findById(userId)
            .orElseThrow { UserNotFoundException("用户不存在") }

        if (!user.isActive()) {
            throw UserNotFoundException("用户不存在")
        }

        return convertToUserInfoResponse(user)
    }

    /**
     * 获取其他用户信息
     */
    // 注意：返回结果包含针对当前查看者的关系字段（isFollowed），缓存 key 必须同时包含 currentUserId
    @Cacheable(value = ["userInfoByViewer"], key = "#userId + ':' + (#currentUserId != null ? #currentUserId : 'anon')")
    override fun getUserInfoById(userId: Long, currentUserId: Long?): UserInfoResponse {
        val user = userRepository.findById(userId)
            .orElseThrow { UserNotFoundException("用户不存在") }

        if (!user.isActive()) {
            throw UserNotFoundException("用户不存在")
        }

        val response = convertToUserInfoResponse(user)

        // 如果有当前用户ID，检查是否已关注（通过 interact-service 的内部 API）
        if (currentUserId != null) {
            try {
                val apiResp = interactFeignClient.existsFollow(currentUserId, userId, internalApiToken)
                if (apiResp != null && apiResp.data == true) {
                    return response.copy(isFollowed = true)
                }
            } catch (e: Exception) {
                logger.warn("failed to query interact-service for follow state: ${e.message}")
            }
        }

        return response
    }

    /**
     * 更新用户信息
     */
    @Transactional
    @org.springframework.cache.annotation.Caching(evict = [
        org.springframework.cache.annotation.CacheEvict(value = ["userInfo"], key = "#userId"),
        org.springframework.cache.annotation.CacheEvict(value = ["userInfoByViewer"], allEntries = true)
    ])
    override fun updateUserInfo(userId: Long, request: UserUpdateRequest): UserInfoResponse {
        val user = userRepository.findById(userId)
            .orElseThrow { UserNotFoundException("用户不存在") }

        // 检查用户名是否重复（如果提供了新用户名）
        if (request.username != null && request.username != user.username) {
            if (userRepository.existsByUsername(request.username)) {
                throw UsernameExistsException("该账号已被使用")
            }
        }

        // 检查个人简介是否包含敏感词
        if (request.signature != null && request.signature.isNotBlank()) {
            logger.debug("检查简介敏感词: {}", request.signature)
            val sensitiveWords = sensitiveWordService.containsAllSensitiveWords(request.signature)
            logger.debug("检测结果: {}", sensitiveWords)
            if (sensitiveWords.isNotEmpty()) {
                logger.warn("用户 {} 的简介包含敏感词: {}", userId, sensitiveWords)
                throw SensitiveWordException("个人简介包含敏感词: ${sensitiveWords.joinToString(", ")}")
            }
        }

        // 更新用户信息
        // 保持存储的 birthday 不被清空；showBirthday 仅控制展示逻辑
        val updatedUser = User(
            id = user.id,
            username = request.username ?: user.username,
            password = user.password,
            email = user.email,
            phone = user.phone,
            nickname = request.nickname ?: user.nickname,
            avatar = request.avatar ?: user.avatar,
            backgroundCover = if (request.clearBackgroundCover) null else (request.backgroundCover ?: user.backgroundCover),
            gender = request.gender ?: user.gender,
            // 始终保留或更新 birthday 字段（不因隐藏而删除）
            birthday = request.birthday ?: user.birthday,
            // showBirthday 控制是否在前端展示，但不删除 birthday 值
            showBirthday = request.showBirthday ?: user.showBirthday,
            signature = request.signature ?: user.signature,
            location = request.location ?: user.location, // 只有当request.location不为null时才更新
            followCount = user.followCount,
            followerCount = user.followerCount,
            videoCount = user.videoCount,
            likeCount = user.likeCount,
            status = user.status,
            createdAt = user.createdAt
        )

        val savedUser = userRepository.save(updatedUser)
        logger.info("User info updated: userId=${userId}")

        return convertToUserInfoResponse(savedUser)
    }

    /**
     * 修改密码
     */
    @Transactional
    override fun changePassword(userId: Long, request: ChangePasswordRequest) {
        val user = userRepository.findById(userId)
            .orElseThrow { UserNotFoundException("用户不存在") }

        // 验证原密码
        if (!passwordEncoder.matches(request.oldPassword, user.password)) {
            throw PasswordErrorException("原密码错误")
        }

        // 更新密码
        val updatedUser = User(
            id = user.id,
            username = user.username,
            password = passwordEncoder.encode(request.newPassword),
            email = user.email,
            phone = user.phone,
            nickname = user.nickname,
            avatar = user.avatar,
            gender = user.gender,
            birthday = user.birthday,
            signature = user.signature,
            followCount = user.followCount,
            followerCount = user.followerCount,
            videoCount = user.videoCount,
            likeCount = user.likeCount,
            status = user.status,
            createdAt = user.createdAt
        )
        userRepository.save(updatedUser)

        logger.info("Password changed: userId=${userId}")
    }

    /**
     * 刷新Token
     */
    override fun refreshToken(request: TokenRefreshRequest): LoginResponse {
        val newToken = jwtUtils.refreshToken(request.refreshToken)
            ?: throw TokenInvalidException("无效的刷新令牌")

        val userId = jwtUtils.getUserIdFromToken(newToken)
        val username = jwtUtils.getUsernameFromToken(newToken)

        val refreshToken = jwtUtils.generateRefreshToken(userId, username)
        val expiresIn = jwtUtils.getRemainingTime(newToken)

        return LoginResponse(
            userId = userId,
            username = username,
            nickname = null, // 刷新token时不一定需要nickname
            token = newToken,
            refreshToken = refreshToken,
            expiresIn = expiresIn
        )
    }

    /**
     * 用户登出
     */
    override fun logout(userId: Long) {
        // TODO: 将Token加入黑名单
        logger.info("User logged out: userId=${userId}")
    }

    /**
     * 搜索用户：按关键字模糊搜索并支持分页，同时排除已关注用户和自己（如果提供了 currentUserId）
     */
    override fun searchUsers(keyword: String, page: Int, pageSize: Int, currentUserId: Long?): List<UserInfoResponse> {
        if (keyword.isBlank()) {
            return emptyList()
        }

        // 从仓库中获取匹配的用户（已按 followerCount 降序）
        val matchedUsers = userRepository.searchUsers(keyword)

        // 如果提供了当前用户ID，则查询该用户已关注的用户ID列表，用于在结果中过滤
        val followingIds: Set<Long> = if (currentUserId != null) {
            userRepository.findFollowingIdsByUserId(currentUserId).toSet()
        } else {
            emptySet()
        }

        // 过滤：排除当前用户自己和已经关注的用户
        val filtered = matchedUsers.filter { user ->
            if (currentUserId != null) {
                user.id != currentUserId && !followingIds.contains(user.id)
            } else {
                true
            }
        }

        // 分页：跳过前 page * pageSize 条，取 pageSize 条
        val fromIndex = (page * pageSize).coerceAtLeast(0)
        if (fromIndex >= filtered.size) {
            return emptyList()
        }
        val toIndex = (fromIndex + pageSize).coerceAtMost(filtered.size)

        val paginatedUsers = filtered.subList(fromIndex, toIndex)

        // 如果有当前用户ID，为每个用户检查关注状态
        val usersWithFollowStatus = if (currentUserId != null) {
            paginatedUsers.map { user ->
                try {
                    val apiResp = interactFeignClient.existsFollow(currentUserId, user.id, internalApiToken)
                    val isFollowed = apiResp != null && apiResp.data == true
                    convertToUserInfoResponse(user).copy(isFollowed = isFollowed)
                } catch (e: Exception) {
                    logger.warn("Failed to check follow status for user ${user.id}: ${e.message}")
                    convertToUserInfoResponse(user) // 默认 isFollowed = false
                }
            }
        } else {
            paginatedUsers.map { convertToUserInfoResponse(it) }
        }

        return usersWithFollowStatus
    }

    /**
     * 获取用户的互关数
     */
    override fun getMutualFollowCount(userId: Long): Long {
        return userRepository.countMutualFollows(userId)
    }

    /**
     * 获取黑名单列表
     */
    override fun getBlacklist(userId: Long): List<UserInfoResponse> {
        val blockedUserIds = blacklistRepository.findBlockedUserIdsByUserId(userId)
        if (blockedUserIds.isEmpty()) {
            return emptyList()
        }
        val users = userRepository.findAllById(blockedUserIds)
        return users.map { convertToUserInfoResponse(it) }
    }

    /**
     * 搜索黑名单用户
     */
    override fun searchBlacklist(userId: Long, keyword: String): List<UserInfoResponse> {
        if (keyword.isBlank()) {
            return getBlacklist(userId)
        }
        val blockedUserIds = blacklistRepository.findBlockedUserIdsByUserId(userId)
        if (blockedUserIds.isEmpty()) {
            return emptyList()
        }
        // 搜索匹配的用户
        val matchedUsers = userRepository.searchUsers(keyword)
        // 过滤出在黑名单中的用户
        val blockedUsers = matchedUsers.filter { it.id in blockedUserIds }
        return blockedUsers.map { convertToUserInfoResponse(it) }
    }

    /**
     * 从黑名单中移除用户
     */
    @Transactional
    override fun removeFromBlacklist(userId: Long, blockedUserId: Long) {
        blacklistRepository.deleteByUserIdAndBlockedUserId(userId, blockedUserId)
        logger.info("User $userId removed user $blockedUserId from blacklist")

        // 恢复聊天状态
        try {
            // 检查是否互关
            val isMutual = checkMutualFollow(userId, blockedUserId)
            val newStatus = if (isMutual) "MUTUAL" else "CONFIRMED"

            // 调用 chat-service 更新聊天状态
            val response = chatFeignClient.updateChatStatus(userId, blockedUserId, newStatus)
            if (response.code == 200) {
                logger.info("Updated chat status for user $userId and $blockedUserId to $newStatus")
            } else {
                logger.warn("Failed to update chat status: ${response.message}")
            }
        } catch (e: Exception) {
            logger.error("Failed to update chat status after removing from blacklist", e)
        }
    }

    /**
     * 获取好友列表（关注+互关+黑名单）
     */
    override fun getFriends(userId: Long): FriendsResponse {
        logger.info("Getting friends list for userId: $userId")

        // 1. 获取关注列表
        val followingIds = try {
            val response = interactFeignClient.getFollowingUserIds(userId, internalApiToken)
            if (response.code == 200 && response.data != null) {
                response.data
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            logger.error("Failed to get following list", e)
            emptyList()
        }

        // 2. 获取互关列表
        val mutualIds = try {
            val response = interactFeignClient.getMutualFollowUserIds(userId, internalApiToken)
            if (response.code == 200 && response.data != null) {
                response.data
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            logger.error("Failed to get mutual follow list", e)
            emptyList()
        }

        // 3. 获取黑名单列表
        val blockedIds = blacklistRepository.findBlockedUserIdsByUserId(userId)

        // 4. 合并所有好友ID（关注 + 互关 + 黑名单）
        val followingList = followingIds ?: emptyList()
        val mutualList = mutualIds ?: emptyList()
        val allFriendIds = (followingList + mutualList + blockedIds).distinct()

        if (allFriendIds.isEmpty()) {
            return FriendsResponse(
                friends = emptyList(),
                total = 0,
                blockedCount = blockedIds.size
            )
        }

        // 5. 批量获取用户信息
        val users = userRepository.findAllById(allFriendIds)

        // 6. 构建好友列表，标记 isMutual 和 isBlocked 状态
        val friends = users.mapNotNull { user ->
            val isBlocked = blockedIds.contains(user.id)
            val isMutual = mutualList.contains(user.id)

            // 如果既不在关注列表，也不在互关列表，也不在黑名单，跳过（理论上不应该发生）
            if (!followingList.contains(user.id) && !isMutual && !isBlocked) {
                return@mapNotNull null
            }

            FriendDto(
                userId = user.id,
                username = user.username,
                nickname = user.nickname,
                avatar = user.avatar,
                isBlocked = isBlocked,
                isMutual = isMutual
            )
        }

        // 7. 按拼音首字母排序（中文优先按拼音，英文按首字母）
        val sortedFriends = friends.sortedWith(compareBy(
            { getPinyinFirstLetter(it.nickname ?: it.username).first().uppercaseChar().let { c -> if (c in 'A'..'Z') c else 'Z' } },
            { it.nickname ?: it.username }
        ))

        return FriendsResponse(
            friends = sortedFriends,
            total = sortedFriends.size,
            blockedCount = blockedIds.size
        )
    }

    /**
     * 获取拼音首字母
     */
    private fun getPinyinFirstLetter(str: String): String {
        if (str.isEmpty()) return "#"
        val firstChar = str[0]
        // 如果是英文字母，直接返回
        if (firstChar in 'a'..'z' || firstChar in 'A'..'Z') {
            return firstChar.uppercase()
        }
        // 如果是数字
        if (firstChar in '0'..'9') {
            return "#"
        }
        // 中文转拼音（简单实现）
        return chineseToPinyin(firstChar)
    }

    /**
     * 简单的中文转拼音首字母实现
     */
    private fun chineseToPinyin(char: Char): String {
        // 常用汉字拼音首字母映射
        val pinyinMap = mapOf(
            '阿' to "A", '啊' to "A", '爱' to "A",
            '八' to "B", '把' to "B", '白' to "B", '百' to "B", '本' to "B",
            '擦' to "C", '菜' to "C", '草' to "C",
            '大' to "D", '的' to "D", '得' to "D",
            '二' to "E",
            '发' to "F", '飞' to "F",
            '个' to "G", '工' to "G",
            '好' to "H", '和' to "H", '很' to "H",
            '一' to "Y", '以' to "Y", '意' to "Y",
            '我' to "W", '无' to "W", '五' to "W",
            '你' to "N", '那' to "N", '能' to "N",
            '他' to "T", '她' to "T", '它' to "T", '天' to "T", '同' to "T",
            '人' to "R", '如' to "R",
            '是' to "S", '说' to "S", '三' to "S",
            '在' to "Z", '中' to "Z", '正' to "Z", '着' to "Z",
            '出' to "C", '初' to "C", '处' to "C",
            '从' to "C", '此' to "C",
            '为' to "W", '位' to "W",
            '有' to "Y", '也' to "Y", '于' to "Y",
            '学' to "X", '下' to "X", '向' to "X",
            '去' to "Q", '其' to "Q", '期' to "Q",
            '可' to "K", '开' to "K",
            '就' to "J", '进' to "J", '将' to "J",
            '来' to "L", '里' to "L", '老' to "L",
            '吗' to "M", '马' to "M", '么' to "M",
            '不' to "B", '部' to "B", '并' to "B",
            '平' to "P", '片' to "P",
            '门' to "M", '明' to "M",
            '年' to "N", '女' to "N",
            '日' to "R", '然' to "R",
            '时' to "S", '十' to "S", '实' to "S",
            '土' to "T", '太' to "T", '同' to "T",
            '外' to "W", '为' to "W",
            '些' to "X", '小' to "X", '心' to "X",
            '已' to "Y", '又' to "Y",
            '在' to "Z", '最' to "Z"
        )
        return pinyinMap[char] ?: "#"
    }

    /**
     * 检查两个用户是否互关
     */
    private fun checkMutualFollow(userId: Long, otherUserId: Long): Boolean {
        return try {
            // 检查 userId 是否关注了 otherUserId
            val userFollowsOther = interactFeignClient.existsFollow(userId, otherUserId, internalApiToken)
            // 检查 otherUserId 是否关注了 userId
            val otherFollowsUser = interactFeignClient.existsFollow(otherUserId, userId, internalApiToken)

            userFollowsOther.data == true && otherFollowsUser.data == true
        } catch (e: Exception) {
            logger.error("Failed to check mutual follow status", e)
            false
        }
    }

    /**
     * 验证用户Token
     */
    override fun validateToken(token: String): Boolean {
        return jwtUtils.validateToken(token)
    }

    /**
     * 从Token获取用户ID
     */
    override fun getUserIdFromToken(token: String): Long {
        return jwtUtils.getUserIdFromToken(token)
    }

    /**
     * 增加用户关注数
     */
    @Transactional
    override fun incrementFollowCount(userId: Long, eventId: String?) {
        // 幂等性：如果提供了 eventId，且已处理则跳过
        if (!eventId.isNullOrBlank()) {
            val processed = processedEventRepository.existsByEventId(eventId)
            if (processed) {
                logger.debug("event $eventId already processed, skip incrementFollowCount for user $userId")
                return
            }
        }
        userRepository.incrementFollowCount(userId)
        logger.debug("Incremented follow count for user: $userId")
        if (!eventId.isNullOrBlank()) {
            processedEventRepository.save(ProcessedEvent(eventId = eventId, createdAt = LocalDateTime.now()))
        }
    }

    /**
     * 增加用户粉丝数
     */
    @Transactional
    override fun incrementFollowerCount(userId: Long, eventId: String?) {
        if (!eventId.isNullOrBlank()) {
            val processed = processedEventRepository.existsByEventId(eventId)
            if (processed) {
                logger.debug("event $eventId already processed, skip incrementFollowerCount for user $userId")
                return
            }
        }
        userRepository.incrementFollowerCount(userId)
        logger.debug("Incremented follower count for user: $userId")
        if (!eventId.isNullOrBlank()) {
            processedEventRepository.save(ProcessedEvent(eventId = eventId, createdAt = LocalDateTime.now()))
        }
    }

    /**
     * 减少用户关注数
     */
    @Transactional
    override fun decrementFollowCount(userId: Long, eventId: String?) {
        if (!eventId.isNullOrBlank()) {
            val processed = processedEventRepository.existsByEventId(eventId)
            if (processed) {
                logger.debug("event $eventId already processed, skip decrementFollowCount for user $userId")
                return
            }
        }
        userRepository.decrementFollowCount(userId)
        logger.debug("Decremented follow count for user: $userId")
        if (!eventId.isNullOrBlank()) {
            processedEventRepository.save(ProcessedEvent(eventId = eventId, createdAt = LocalDateTime.now()))
        }
    }

    /**
     * 减少用户粉丝数
     */
    @Transactional
    override fun decrementFollowerCount(userId: Long, eventId: String?) {
        if (!eventId.isNullOrBlank()) {
            val processed = processedEventRepository.existsByEventId(eventId)
            if (processed) {
                logger.debug("event $eventId already processed, skip decrementFollowerCount for user $userId")
                return
            }
        }
        userRepository.decrementFollowerCount(userId)
        logger.debug("Decremented follower count for user: $userId")
        if (!eventId.isNullOrBlank()) {
            processedEventRepository.save(ProcessedEvent(eventId = eventId, createdAt = LocalDateTime.now()))
        }
    }

    /**
     * 增加用户视频数
     */
    @Transactional
    override fun incrementVideoCount(userId: Long) {
        userRepository.incrementVideoCount(userId)
        logger.debug("Incremented video count for user: $userId")
    }

    /**
     * 增加用户获赞数
     */
    @Transactional
    override fun incrementLikeCount(userId: Long) {
        userRepository.incrementLikeCount(userId)
        logger.debug("Incremented like count for user: $userId")
    }

    /**
     * 减少用户获赞数
     */
    @Transactional
    override fun decrementLikeCount(userId: Long) {
        userRepository.decrementLikeCount(userId)
        logger.debug("Decremented like count for user: $userId")
    }

    /**
     * 减少用户视频数
     */
    @Transactional
    override fun decrementVideoCount(userId: Long) {
        userRepository.decrementVideoCount(userId)
        logger.debug("Decremented video count for user: $userId")
    }

    /**
     * 减少用户获赞数（指定数量）
     */
    @Transactional
    override fun decrementLikeCountBy(userId: Long, count: Long) {
        userRepository.decrementLikeCountBy(userId, count)
        logger.debug("Decremented like count for user: $userId by $count")
    }

    /**
     * 通过手机号找回账号并重置密码
     */
    override fun recoverAccountByPhone(phone: String, verificationCode: String, newPassword: String): AccountRecoveryResponse {
        logger.info("Account recovery by phone: $phone")

        // 查找用户
        val user = userRepository.findByPhone(phone).orElse(null)
            ?: throw UserNotFoundException("该手机号未注册")

        // 验证用户状态
        if (!user.isActive()) {
            throw AuthenticationException("账号已被禁用")
        }

        // 更新密码
        val updatedUser = User(
            id = user.id,
            username = user.username,
            password = passwordEncoder.encode(newPassword),
            email = user.email,
            phone = user.phone,
            nickname = user.nickname,
            avatar = user.avatar,
            gender = user.gender,
            birthday = user.birthday,
            signature = user.signature,
            followCount = user.followCount,
            followerCount = user.followerCount,
            videoCount = user.videoCount,
            likeCount = user.likeCount,
            status = user.status,
            createdAt = user.createdAt
        )
        userRepository.save(updatedUser)

        logger.info("Password reset successful for user: ${user.username}")

        return AccountRecoveryResponse(
            username = user.username,
            message = "密码重置成功，请使用新密码登录"
        )
    }

    /**
     * 通过邮箱找回账号并重置密码
     */
    override fun recoverAccountByEmail(email: String, verificationCode: String, newPassword: String): AccountRecoveryResponse {
        logger.info("Account recovery by email: $email")

        // 查找用户
        val user = userRepository.findByEmail(email).orElse(null)
            ?: throw UserNotFoundException("该邮箱未注册")

        // 验证用户状态
        if (!user.isActive()) {
            throw AuthenticationException("账号已被禁用")
        }

        // 更新密码
        val updatedUser = User(
            id = user.id,
            username = user.username,
            password = passwordEncoder.encode(newPassword),
            email = user.email,
            phone = user.phone,
            nickname = user.nickname,
            avatar = user.avatar,
            gender = user.gender,
            birthday = user.birthday,
            signature = user.signature,
            followCount = user.followCount,
            followerCount = user.followerCount,
            videoCount = user.videoCount,
            likeCount = user.likeCount,
            status = user.status,
            createdAt = user.createdAt
        )
        userRepository.save(updatedUser)

        logger.info("Password reset successful for user: ${user.username}")

        return AccountRecoveryResponse(
            username = user.username,
            message = "密码重置成功，请使用新密码登录"
        )
    }

    /**
     * 检查手机号是否存在
     */
    override fun isPhoneExists(phone: String): Boolean {
        return userRepository.findByPhone(phone).isPresent
    }

    /**
     * 检查邮箱是否存在
     */
    override fun isEmailExists(email: String): Boolean {
        return userRepository.findByEmail(email).isPresent
    }

    /**
     * 根据用户ID查找用户
     */
    override fun findById(userId: Long): User? {
        return userRepository.findById(userId).orElse(null)
    }

    /**
     * 转换用户实体为响应DTO
     */
    private fun convertToUserInfoResponse(user: User): UserInfoResponse {
        val mutualFollowCount = getMutualFollowCount(user.id)
        return UserInfoResponse(
            userId = user.id,
            username = user.username,
            nickname = user.nickname ?: user.username,
            avatar = user.avatar,
            backgroundCover = user.backgroundCover,
            gender = user.gender,
            birthday = user.birthday?.toString(),
            showBirthday = user.showBirthday,
            signature = user.signature,
            location = user.location,
            followCount = user.followCount,
            followerCount = user.followerCount,
            videoCount = user.videoCount,
            likeCount = user.likeCount,
            mutualFollowCount = mutualFollowCount,
            createdAt = user.createdAt.toString()
        )
    }

    /**
     * 生成测试token（仅用于开发测试）
     */
    override fun generateTestToken(userId: Long, username: String): String {
        logger.info("Generating test token for user: userId=$userId, username=$username")
        return jwtUtils.generateToken(userId, username, listOf("USER"))
    }
}
