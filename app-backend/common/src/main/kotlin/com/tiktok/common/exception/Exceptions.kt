package com.tiktok.common.exception

/**
 * 业务异常基类
 */
open class BusinessException(
    val code: Int,
    message: String,
    val httpStatus: Int = 500
) : RuntimeException(message)

/**
 * 认证异常
 */
open class AuthenticationException(message: String = "认证失败") : BusinessException(1004, message, 401)

/**
 * 权限异常
 */
class AuthorizationException(message: String = "权限不足") : BusinessException(1006, message, 403)

/**
 * 资源不存在异常
 */
open class ResourceNotFoundException(message: String = "资源不存在") : BusinessException(1007, message, 404)

/**
 * 参数错误异常
 */
class ParameterException(message: String = "参数错误") : BusinessException(1001, message, 400)

/**
 * 用户不存在异常
 */
class UserNotFoundException(message: String = "用户不存在") : ResourceNotFoundException(message)

/**
 * 密码错误异常
 */
class PasswordErrorException(message: String = "密码错误") : AuthenticationException(message)

/**
 * Token无效异常
 */
class TokenInvalidException(message: String = "Token无效") : AuthenticationException(message)

/**
 * Token过期异常
 */
class TokenExpiredException(message: String = "Token已过期") : AuthenticationException(message)

/**
 * 操作过于频繁异常
 */
class TooManyRequestsException(message: String = "操作过于频繁，请稍后再试") : BusinessException(1009, message, 429)

/**
 * 重复操作异常
 */
open class DuplicateOperationException(message: String = "重复操作") : BusinessException(1010, message, 409)

/**
 * 用户名已存在异常
 */
class UsernameExistsException(message: String = "用户名已存在，请选择其他用户名") : DuplicateOperationException(message)

/**
 * 邮箱已被注册异常
 */
class EmailExistsException(message: String = "邮箱已被注册，请使用其他邮箱") : DuplicateOperationException(message)

/**
 * 手机号已被注册异常
 */
class PhoneExistsException(message: String = "手机号已被注册，请使用其他手机号") : DuplicateOperationException(message)

/**
 * 敏感词异常
 */
class SensitiveWordException(message: String = "内容包含敏感词") : BusinessException(1011, message, 400)
