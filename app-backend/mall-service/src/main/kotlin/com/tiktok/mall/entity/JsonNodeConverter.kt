package com.tiktok.mall.entity

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import javax.persistence.AttributeConverter
import javax.persistence.Converter

/**
 * JSON 字段转换器：将 JsonNode 与数据库中的 JSON 文本相互转换
 * 使用场景：product_skus.attrs 字段为 JSON 类型
 */
@Converter(autoApply = false)
class JsonNodeConverter : AttributeConverter<JsonNode, String> {
    private val mapper = ObjectMapper()

    override fun convertToDatabaseColumn(attribute: JsonNode?): String? {
        return attribute?.let { mapper.writeValueAsString(it) }
    }

    override fun convertToEntityAttribute(dbData: String?): JsonNode? {
        return dbData?.let { mapper.readTree(it) }
    }
}

