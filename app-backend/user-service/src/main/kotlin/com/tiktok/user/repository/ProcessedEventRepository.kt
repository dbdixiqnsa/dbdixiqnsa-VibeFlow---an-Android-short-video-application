package com.tiktok.user.repository

import com.tiktok.user.entity.ProcessedEvent
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface ProcessedEventRepository : JpaRepository<ProcessedEvent, Long> {
    fun existsByEventId(eventId: String): Boolean
}

