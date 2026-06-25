package com.tiktok.user.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 记录已经被处理过的事件ID，用于幂等性保证
 */
@Entity
@Table(name = "processed_events", indexes = [Index(name = "idx_event_id", columnList = "eventId")])
data class ProcessedEvent(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false, unique = true)
    val eventId: String,

    @Column(nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now()
)

