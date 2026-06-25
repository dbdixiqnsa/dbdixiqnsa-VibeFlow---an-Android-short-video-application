package com.tiktok.chat.repository

import com.tiktok.chat.entity.Message
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

/**
 * 消息数据访问层
 */
@Repository
interface MessageRepository : JpaRepository<Message, Long> {

    /**
     * 获取用户的未读消息
     */
    fun findByReceiverIdAndIsRead(userId: Long, isRead: Boolean): List<Message>

    /**
     * 获取两个用户之间的消息
     */
    fun findBySenderIdAndReceiverIdOrReceiverIdAndSenderId(
        senderId1: Long, receiverId1: Long,
        senderId2: Long, receiverId2: Long
    ): List<Message>

    /**
     * 获取用户的消息（发送或接收的）
     */
    fun findBySenderIdOrReceiverId(senderId: Long, receiverId: Long): List<Message>

    /**
     * 获取指定时间之后的消息
     */
    fun findByCreatedAtAfter(afterTime: LocalDateTime): List<Message>

    /**
     * 删除用户之间的消息
     */
    fun deleteBySenderIdAndReceiverIdOrReceiverIdAndSenderId(
        senderId1: Long, receiverId1: Long,
        senderId2: Long, receiverId2: Long
    ): Long

    /**
     * 统计发送者发送给接收者的消息数量
     */
    fun countBySenderIdAndReceiverId(senderId: Long, receiverId: Long): Int
}