package com.arcalinki.config

data class DataSourceConfig(
    val jdbcUrl: String,
    val username: String,
    val password: String,
    val driverClassName: String,
)
