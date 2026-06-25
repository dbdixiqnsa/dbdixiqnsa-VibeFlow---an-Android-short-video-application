package com.tiktok.mall.config

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.core.JdbcTemplate
import javax.sql.DataSource

/**
 * 数据库配置类：显式配置 JdbcTemplate Bean
 */
@Configuration
open class DatabaseConfig @Autowired constructor(
    private val dataSource: DataSource
) {
    @Bean
    open fun jdbcTemplate(): JdbcTemplate {
        return JdbcTemplate(dataSource)
    }
}
