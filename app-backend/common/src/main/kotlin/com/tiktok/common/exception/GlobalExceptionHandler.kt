package com.tiktok.common.exception

import com.tiktok.common.model.ApiResponse
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.validation.BindException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import javax.validation.ConstraintViolationException

/**
 * 全局异常处理器
 */
@RestControllerAdvice
class GlobalExceptionHandler {

    private val logger by lazy { LoggerFactory.getLogger(GlobalExceptionHandler::class.java) }

    @ExceptionHandler(BusinessException::class)
    fun handleBusinessException(e: BusinessException): ResponseEntity<ApiResponse<Any>> {
        logger.warn("Business exception: ${e.message}", e)
        return ResponseEntity(
            ApiResponse.error<Any>(e.code, e.message ?: "业务异常"),
            HttpStatus.valueOf(e.httpStatus)
        )
    }

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidationException(e: MethodArgumentNotValidException): ResponseEntity<ApiResponse<Any>> {
        logger.warn("Validation exception: ${e.message}", e)
        val errorMessage = e.bindingResult.fieldErrors
            .joinToString("; ") { "${it.field}: ${it.defaultMessage}" }
        return ResponseEntity(
            ApiResponse.badRequest<Any>(errorMessage),
            HttpStatus.BAD_REQUEST
        )
    }

    @ExceptionHandler(BindException::class)
    fun handleBindException(e: BindException): ResponseEntity<ApiResponse<Any>> {
        logger.warn("Bind exception: ${e.message}", e)
        val errorMessage = e.bindingResult.fieldErrors
            .joinToString("; ") { "${it.field}: ${it.defaultMessage}" }
        return ResponseEntity(
            ApiResponse.badRequest<Any>(errorMessage),
            HttpStatus.BAD_REQUEST
        )
    }

    @ExceptionHandler(ConstraintViolationException::class)
    fun handleConstraintViolationException(e: ConstraintViolationException): ResponseEntity<ApiResponse<Any>> {
        logger.warn("Constraint violation exception: ${e.message}", e)
        return ResponseEntity(
            ApiResponse.badRequest<Any>(e.message ?: "参数校验失败"),
            HttpStatus.BAD_REQUEST
        )
    }

    @ExceptionHandler(AuthenticationException::class)
    fun handleAuthenticationException(e: AuthenticationException): ResponseEntity<ApiResponse<Any>> {
        logger.warn("Authentication exception: ${e.message}", e)
        return ResponseEntity(
            ApiResponse.unauthorized<Any>(e.message ?: "认证失败"),
            HttpStatus.UNAUTHORIZED
        )
    }

    @ExceptionHandler(AuthorizationException::class)
    fun handleAuthorizationException(e: AuthorizationException): ResponseEntity<ApiResponse<Any>> {
        logger.warn("Authorization exception: ${e.message}", e)
        return ResponseEntity(
            ApiResponse.forbidden<Any>(e.message ?: "权限不足"),
            HttpStatus.FORBIDDEN
        )
    }

    @ExceptionHandler(ResourceNotFoundException::class)
    fun handleResourceNotFoundException(e: ResourceNotFoundException): ResponseEntity<ApiResponse<Any>> {
        logger.warn("Resource not found exception: ${e.message}", e)
        return ResponseEntity(
            ApiResponse.notFound<Any>(e.message ?: "资源不存在"),
            HttpStatus.NOT_FOUND
        )
    }

    @ExceptionHandler(NoSuchElementException::class)
    fun handleNoSuchElementException(e: NoSuchElementException): ResponseEntity<ApiResponse<Any>> {
        logger.warn("No such element exception: ${e.message}", e)
        return ResponseEntity(
            ApiResponse.notFound<Any>(e.message ?: "资源不存在"),
            HttpStatus.NOT_FOUND
        )
    }

    @ExceptionHandler(Exception::class)
    fun handleException(e: Exception): ResponseEntity<ApiResponse<Any>> {
        logger.error("Unexpected exception: ${e.message}", e)
        return ResponseEntity(
            ApiResponse.errorResp<Any>("系统内部错误"),
            HttpStatus.INTERNAL_SERVER_ERROR
        )
    }
}
