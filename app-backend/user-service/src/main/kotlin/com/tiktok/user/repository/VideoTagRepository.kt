package com.tiktok.user.repository

import com.tiktok.user.entity.VideoTag
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.Optional

@Repository
interface VideoTagRepository : JpaRepository<VideoTag, Long> {

    fun findByTagName(tagName: String): Optional<VideoTag>

    @Modifying
    @Query("UPDATE VideoTag vt SET vt.usageCount = vt.usageCount + 1 WHERE vt.tagName = :tagName")
    fun incrementUsageCount(@Param("tagName") tagName: String)

    @Modifying
    @Query("UPDATE VideoTag vt SET vt.usageCount = vt.usageCount - 1 WHERE vt.tagName = :tagName AND vt.usageCount > 0")
    fun decrementUsageCount(@Param("tagName") tagName: String)
}
