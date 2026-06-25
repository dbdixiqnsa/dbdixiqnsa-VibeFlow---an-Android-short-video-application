package com.tiktok.user.repository

import com.tiktok.user.entity.SensitiveWord
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/**
 * 敏感词仓储接口
 */
@Repository
interface SensitiveWordRepository : JpaRepository<SensitiveWord, Long> {

    /**
     * 查询所有启用的敏感词
     */
    fun findByStatus(status: Int): List<SensitiveWord>
}
