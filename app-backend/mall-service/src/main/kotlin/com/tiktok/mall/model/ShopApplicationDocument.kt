package com.tiktok.mall.model

import java.time.LocalDateTime
import javax.persistence.*

@Entity
@Table(name = "shop_application_documents")
data class ShopApplicationDocument(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "application_id", nullable = false)
    val applicationId: Long = 0,

    @Column(name = "doc_type")
    val docType: String? = null,

    @Column(name = "url", nullable = false)
    val url: String = "",

    @Column(name = "filename")
    val filename: String? = null,

    @Column(name = "uploaded_by")
    val uploadedBy: Long? = null,

    @Column(name = "uploaded_at")
    var uploadedAt: LocalDateTime? = null
)

